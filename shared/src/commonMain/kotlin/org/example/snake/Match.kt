package org.example.snake

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlin.random.Random
import kotlin.time.TimeSource

enum class MatchType(val id: String, val title: String) {
    BATTLE("battle", "1 VS 1 BATTLE"),
    RACE("race", "SEED RACE"),
}

enum class Phase { CONNECTING, WAITING, COUNTDOWN, PLAYING, RESULT, FAILED }

enum class MatchResult { WIN, LOSE, DRAW }

class Match(
    private val scope: CoroutineScope,
    val code: String,
    val side: Side,
    type: MatchType,
    private val myName: String,
    private val onChange: () -> Unit,
) {
    var type = type; private set
    var phase = Phase.CONNECTING; private set
    var peerName = "RIVAL"; private set
    var countdown = 0; private set
    var result: MatchResult? = null; private set
    var note: String? = null; private set
    var meReady = false; private set
    var peerReady = false; private set
    var peerGone = false; private set
    var wins = 0; private set
    var losses = 0; private set

    var duel = DuelGame(); private set
    var race = SnakeGame(DuelGame.WIDTH, DuelGame.HEIGHT); private set
    var raceLeftMs = RACE_MS; private set
    var raceDone = false; private set
    var peerScore = 0; private set
    var peerDone = false; private set

    private val me = Random.nextLong().toString(36)
    private var peerId: String? = null
    private var lastHeard = TimeSource.Monotonic.markNow()
    private var roundJob: Job? = null
    private var pingJob: Job? = null
    private var round = 0
    private val room = RealtimeRoom(code, ::onEvent)

    val isHost get() = side == Side.HOST

    val rivalSide get() = if (isHost) Side.GUEST else Side.HOST

    fun start() {
        room.start(scope, onJoined = ::joined, onFailed = ::fail)
        pingJob = scope.launch {
            while (true) {
                delay(1000)
                send("ping")
                if (phase == Phase.RESULT && !peerGone) {
                    if (type == MatchType.BATTLE && isHost) sendState()
                    if (type == MatchType.RACE) sendRace()
                }
                val active = phase == Phase.COUNTDOWN || phase == Phase.PLAYING || phase == Phase.RESULT
                if (active && !peerGone && lastHeard.elapsedNow().inWholeMilliseconds > PEER_TIMEOUT_MS) peerLeft()
            }
        }
    }

    private fun changed() = onChange()

    private fun send(event: String, build: kotlinx.serialization.json.JsonObjectBuilder.() -> Unit = {}) {
        room.send(event, buildJsonObject {
            put("from", me)
            build()
        })
    }

    private fun joined() {
        if (isHost) {
            phase = Phase.WAITING
        } else {
            send("hello") { put("name", myName) }
            scope.launch {
                delay(JOIN_TIMEOUT_MS)
                if (phase == Phase.CONNECTING) fail("ROOM NOT FOUND OR FULL")
            }
        }
        changed()
    }

    private fun fail(reason: String) {
        if (phase == Phase.RESULT) {
            peerGone = true
            note = reason
        } else if (phase == Phase.PLAYING || phase == Phase.COUNTDOWN) {
            roundJob?.cancel()
            note = reason
            phase = Phase.FAILED
        } else {
            note = reason
            phase = Phase.FAILED
        }
        changed()
    }

    private fun onEvent(event: String, payload: JsonObject) {
        val from = payload.text("from") ?: return
        val known = peerId
        if (known != null && from != known) return
        if (known == null) {
            val accept = (isHost && event == "hello" && phase == Phase.WAITING) ||
                (!isHost && event == "start" && payload.text("to") == me)
            if (!accept) return
            peerId = from
        }
        lastHeard = TimeSource.Monotonic.markNow()
        when (event) {
            "hello" -> if (isHost && phase == Phase.WAITING) {
                peerName = payload.text("name") ?: "RIVAL"
                hostNewRound()
            }
            "start" -> if (!isHost && payload.text("to") == me) {
                type = MatchType.entries.firstOrNull { it.id == payload.text("type") } ?: type
                peerName = payload.text("name") ?: "RIVAL"
                beginRound(payload.number("seed") ?: 0)
            }
            "input" -> if (isHost && type == MatchType.BATTLE && phase == Phase.PLAYING) {
                dirOf(payload.text("d"))?.let { duel.turn(Side.GUEST, it) }
            }
            "state" -> if (!isHost && type == MatchType.BATTLE && (phase == Phase.PLAYING || phase == Phase.COUNTDOWN) &&
                (payload.number("r") ?: round) == round
            ) {
                if (phase == Phase.COUNTDOWN) phase = Phase.PLAYING
                duel.load(payload)
                if (duel.over) finishBattle()
            }
            "race" -> if (type == MatchType.RACE && (phase == Phase.PLAYING || phase == Phase.COUNTDOWN)) {
                if ((payload.number("r") ?: round) == round) {
                    peerScore = payload.number("s") ?: peerScore
                    peerDone = payload.text("d") == "true"
                    checkRaceEnd()
                }
            }
            "rematch" -> if (phase == Phase.RESULT) {
                peerReady = true
                maybeRematch()
            }
            "bye" -> peerLeft()
        }
        changed()
    }

    private fun hostNewRound() {
        val seed = Random.nextInt(1, Int.MAX_VALUE)
        send("start") {
            put("to", peerId)
            put("type", type.id)
            put("name", myName)
            put("seed", seed)
        }
        beginRound(seed)
    }

    private fun beginRound(seed: Int) {
        round++
        roundJob?.cancel()
        meReady = false
        peerReady = false
        result = null
        note = null
        duel = DuelGame(random = Random(seed))
        race = SnakeGame(
            DuelGame.WIDTH, DuelGame.HEIGHT, Random(seed),
            goldenChance = 60, foodRandom = Random(seed),
        )
        raceLeftMs = RACE_MS
        raceDone = false
        peerScore = 0
        peerDone = false
        phase = Phase.COUNTDOWN
        countdown = 3
        changed()
        roundJob = scope.launch {
            while (countdown > 0) {
                delay(1000)
                countdown--
                changed()
            }
            if (phase != Phase.COUNTDOWN) return@launch
            phase = Phase.PLAYING
            changed()
            when {
                type == MatchType.BATTLE && isHost -> hostLoop()
                type == MatchType.RACE -> raceLoop()
            }
        }
    }

    private suspend fun hostLoop() {
        while (phase == Phase.PLAYING) {
            delay(duel.tickMillis)
            duel.tick()
            sendState()
            changed()
            if (duel.over) finishBattle()
        }
    }

    private suspend fun raceLoop() {
        race.togglePause()
        var lastSent = -1
        while (phase == Phase.PLAYING && !raceDone) {
            delay(race.tickMillis)
            race.tick()
            raceLeftMs -= race.tickMillis
            if (race.status == Status.OVER || raceLeftMs <= 0) {
                raceLeftMs = raceLeftMs.coerceAtLeast(0)
                raceDone = true
            }
            if (race.score != lastSent || raceDone) {
                lastSent = race.score
                sendRace()
            }
            changed()
        }
        while (phase == Phase.PLAYING) {
            delay(1000)
            sendRace()
        }
    }

    private fun sendState() = room.send("state", buildJsonObject {
        put("from", me)
        put("r", round)
        duel.snapshot().forEach { (k, v) -> put(k, v) }
    })

    private fun sendRace() = send("race") {
        put("r", round)
        put("s", race.score)
        put("d", raceDone.toString())
    }

    private fun checkRaceEnd() {
        if (phase != Phase.PLAYING || !raceDone || !peerDone) return
        finish(
            when {
                race.score > peerScore -> MatchResult.WIN
                race.score < peerScore -> MatchResult.LOSE
                else -> MatchResult.DRAW
            }
        )
    }

    private fun finishBattle() {
        if (phase != Phase.PLAYING) return
        finish(
            when (duel.outcome) {
                Outcome.DRAW, Outcome.NONE -> MatchResult.DRAW
                Outcome.HOST -> if (isHost) MatchResult.WIN else MatchResult.LOSE
                Outcome.GUEST -> if (isHost) MatchResult.LOSE else MatchResult.WIN
            }
        )
    }

    private fun finish(r: MatchResult) {
        result = r
        if (r == MatchResult.WIN) wins++
        if (r == MatchResult.LOSE) losses++
        phase = Phase.RESULT
        changed()
    }

    private fun peerLeft() {
        if (peerGone) return
        peerGone = true
        note = "RIVAL LEFT THE ROOM"
        when (phase) {
            Phase.COUNTDOWN, Phase.PLAYING -> {
                roundJob?.cancel()
                finish(MatchResult.WIN)
            }
            Phase.CONNECTING, Phase.WAITING -> phase = Phase.FAILED
            else -> Unit
        }
        changed()
    }

    fun input(d: Dir) {
        if (phase != Phase.PLAYING && phase != Phase.COUNTDOWN) return
        when (type) {
            MatchType.BATTLE ->
                if (isHost) duel.turn(Side.HOST, d) else send("input") { put("d", d.name) }
            MatchType.RACE -> if (phase == Phase.PLAYING && !raceDone) race.turn(d)
        }
    }

    fun rematch() {
        if (phase != Phase.RESULT || peerGone || meReady) return
        meReady = true
        send("rematch")
        maybeRematch()
        changed()
    }

    private fun maybeRematch() {
        if (isHost && meReady && peerReady) hostNewRound()
    }

    fun leave() {
        send("bye")
        roundJob?.cancel()
        pingJob?.cancel()
        scope.launch {
            delay(300)
            room.close()
        }
    }

    private fun dirOf(name: String?) = Dir.entries.firstOrNull { it.name == name }

    companion object {
        const val RACE_MS = 60_000L
        const val PEER_TIMEOUT_MS = 6_000L
        const val JOIN_TIMEOUT_MS = 6_000L
    }
}
