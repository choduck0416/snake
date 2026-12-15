package org.example.snake

import io.ktor.client.HttpClient
import io.ktor.client.plugins.websocket.WebSockets
import io.ktor.client.plugins.websocket.webSocket
import io.ktor.websocket.Frame
import io.ktor.websocket.readText
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject
import kotlin.coroutines.cancellation.CancellationException

class RealtimeRoom(
    code: String,
    private val onEvent: (String, JsonObject) -> Unit,
) {
    private val topic = "realtime:snake-room-$code"
    private val json = Json { ignoreUnknownKeys = true }
    private val queue = Channel<String>(Channel.UNLIMITED)
    private var client: HttpClient? = null
    private var job: Job? = null
    private var ref = 1
    private var closed = false

    var joined = false
        private set

    private fun frame(topic: String, event: String, payload: JsonObject, joinRef: Boolean = true): String {
        ref++
        return buildJsonObject {
            put("topic", topic)
            put("event", event)
            put("payload", payload)
            put("ref", ref.toString())
            if (joinRef) put("join_ref", "1")
        }.toString()
    }

    fun start(scope: CoroutineScope, onJoined: () -> Unit, onFailed: (String) -> Unit) {
        if (!OnlineConfig.URL.startsWith("http")) { onFailed("ONLINE NOT CONFIGURED"); return }
        val url = OnlineConfig.URL.replaceFirst("http", "ws") +
            "/realtime/v1/websocket?apikey=${OnlineConfig.KEY}&vsn=1.0.0"
        val http = HttpClient { install(WebSockets) }
        client = http
        job = scope.launch {
            try {
                http.webSocket(url) {
                    val join = buildJsonObject {
                        put("topic", topic)
                        put("event", "phx_join")
                        putJsonObject("payload") {
                            putJsonObject("config") {
                                putJsonObject("broadcast") { put("self", false); put("ack", false) }
                                putJsonObject("presence") { put("key", ""); put("enabled", false) }
                                putJsonArray("postgres_changes") {}
                                put("private", false)
                            }
                        }
                        put("ref", "1")
                        put("join_ref", "1")
                    }
                    send(Frame.Text(join.toString()))
                    val heartbeat = launch {
                        while (isActive) {
                            delay(25_000)
                            send(Frame.Text(frame("phoenix", "heartbeat", JsonObject(emptyMap()), joinRef = false)))
                        }
                    }
                    val writer = launch {
                        for (message in queue) send(Frame.Text(message))
                    }
                    try {
                        for (incomingFrame in incoming) {
                            if (incomingFrame !is Frame.Text) continue
                            val obj = runCatching { json.parseToJsonElement(incomingFrame.readText()).jsonObject }
                                .getOrNull() ?: continue
                            val payload = obj["payload"] as? JsonObject ?: continue
                            when (obj["event"]?.jsonPrimitive?.content) {
                                "phx_reply" -> if (obj["ref"]?.jsonPrimitive?.content == "1" && !joined) {
                                    if (payload["status"]?.jsonPrimitive?.content == "ok") {
                                        joined = true
                                        onJoined()
                                    } else {
                                        onFailed("JOIN FAILED")
                                    }
                                }
                                "broadcast" -> {
                                    val event = payload["event"]?.jsonPrimitive?.content ?: continue
                                    onEvent(event, payload["payload"] as? JsonObject ?: JsonObject(emptyMap()))
                                }
                                "phx_error", "phx_close" -> if (!closed) onFailed("CONNECTION LOST")
                            }
                        }
                    } finally {
                        heartbeat.cancel()
                        writer.cancel()
                    }
                }
                if (!closed) onFailed("CONNECTION LOST")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (!closed) onFailed("CONNECTION FAILED")
            }
        }
    }

    fun send(event: String, payload: JsonObject) {
        if (!joined || closed) return
        val body = buildJsonObject {
            put("type", "broadcast")
            put("event", event)
            put("payload", payload)
        }
        queue.trySend(frame(topic, "broadcast", body))
    }

    fun close() {
        if (closed) return
        closed = true
        queue.close()
        job?.cancel()
        client?.close()
    }

    companion object {
        private const val CODE_CHARS = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"
        const val CODE_LENGTH = 4

        fun newCode(random: kotlin.random.Random = kotlin.random.Random.Default) =
            (1..CODE_LENGTH).map { CODE_CHARS[random.nextInt(CODE_CHARS.length)] }.joinToString("")

        fun cleanCode(raw: String) = raw.uppercase().filter { it in CODE_CHARS }.take(CODE_LENGTH)
    }
}

internal fun JsonObject.text(key: String): String? = (this[key] as? JsonPrimitive)?.content

internal fun JsonObject.number(key: String): Int? = (this[key] as? JsonPrimitive)?.content?.toIntOrNull()
