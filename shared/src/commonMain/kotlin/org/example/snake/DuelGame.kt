package org.example.snake

import kotlin.random.Random
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put

enum class Side { HOST, GUEST }

enum class Outcome { NONE, HOST, GUEST, DRAW }

class DuelGame(
    val width: Int = WIDTH,
    val height: Int = HEIGHT,
    private val random: Random = Random.Default,
) {
    var host: List<Cell> = emptyList(); private set
    var guest: List<Cell> = emptyList(); private set
    var food: Cell = Cell(0, 0); private set
    var hostScore = 0; private set
    var guestScore = 0; private set
    var outcome = Outcome.NONE; private set
    var tickCount = 0; private set

    private var hostDir = Dir.RIGHT
    private var guestDir = Dir.LEFT
    private val hostPending = ArrayDeque<Dir>()
    private val guestPending = ArrayDeque<Dir>()

    init { reset() }

    val over get() = outcome != Outcome.NONE

    val tickMillis: Long get() = (130 - (hostScore + guestScore) * 2).coerceAtLeast(80).toLong()

    fun reset() {
        val top = height / 4
        val bottom = height - 1 - height / 4
        host = listOf(Cell(4, top), Cell(3, top), Cell(2, top))
        guest = listOf(Cell(width - 5, bottom), Cell(width - 4, bottom), Cell(width - 3, bottom))
        hostDir = Dir.RIGHT
        guestDir = Dir.LEFT
        hostPending.clear()
        guestPending.clear()
        hostScore = 0
        guestScore = 0
        outcome = Outcome.NONE
        tickCount = 0
        food = spawnFood()
    }

    fun turn(side: Side, d: Dir) {
        if (over) return
        val queue = if (side == Side.HOST) hostPending else guestPending
        val last = queue.lastOrNull() ?: if (side == Side.HOST) hostDir else guestDir
        if (d == last || d.isOpposite(last)) return
        if (queue.size < 3) queue.addLast(d)
    }

    fun snake(side: Side) = if (side == Side.HOST) host else guest

    fun score(side: Side) = if (side == Side.HOST) hostScore else guestScore

    fun tick() {
        if (over) return
        tickCount++
        hostPending.removeFirstOrNull()?.let { hostDir = it }
        guestPending.removeFirstOrNull()?.let { guestDir = it }

        val nextHost = Cell(host.first().x + hostDir.dx, host.first().y + hostDir.dy)
        val nextGuest = Cell(guest.first().x + guestDir.dx, guest.first().y + guestDir.dy)
        val hostEats = nextHost == food
        val guestEats = nextGuest == food
        val hostBody = if (hostEats) host else host.dropLast(1)
        val guestBody = if (guestEats) guest else guest.dropLast(1)

        fun dies(next: Cell, other: Cell) =
            next.x !in 0 until width || next.y !in 0 until height ||
                next in hostBody || next in guestBody || next == other

        val hostDead = dies(nextHost, nextGuest)
        val guestDead = dies(nextGuest, nextHost)
        if (hostDead || guestDead) {
            outcome = when {
                hostDead && guestDead -> when {
                    host.size > guest.size -> Outcome.HOST
                    guest.size > host.size -> Outcome.GUEST
                    else -> Outcome.DRAW
                }
                hostDead -> Outcome.GUEST
                else -> Outcome.HOST
            }
            return
        }

        host = listOf(nextHost) + hostBody
        guest = listOf(nextGuest) + guestBody
        if (hostEats) hostScore++
        if (guestEats) guestScore++
        if (hostEats || guestEats) food = spawnFood()
    }

    private fun spawnFood(): Cell {
        val taken = (host + guest).toHashSet()
        return (0 until width * height)
            .map { Cell(it % width, it / width) }
            .filter { it !in taken }
            .randomOrNull(random) ?: Cell(0, 0)
    }

    private fun List<Cell>.pack() = JsonArray(map { JsonPrimitive(it.y * width + it.x) })

    private fun JsonObject.cells(key: String) =
        this[key]?.jsonArray?.map { val i = it.jsonPrimitive.int; Cell(i % width, i / width) } ?: emptyList()

    fun snapshot(): JsonObject = buildJsonObject {
        put("t", tickCount)
        put("h", host.pack())
        put("g", guest.pack())
        put("f", food.y * width + food.x)
        put("hs", hostScore)
        put("gs", guestScore)
        put("o", outcome.ordinal)
    }

    fun load(state: JsonObject) {
        val t = state["t"]?.jsonPrimitive?.int ?: return
        if (t < tickCount && t != 0) return
        tickCount = t
        host = state.cells("h")
        guest = state.cells("g")
        val f = state["f"]?.jsonPrimitive?.int ?: 0
        food = Cell(f % width, f / width)
        hostScore = state["hs"]?.jsonPrimitive?.int ?: 0
        guestScore = state["gs"]?.jsonPrimitive?.int ?: 0
        outcome = Outcome.entries[state["o"]?.jsonPrimitive?.int ?: 0]
    }

    companion object {
        const val WIDTH = 18
        const val HEIGHT = 16
    }
}
