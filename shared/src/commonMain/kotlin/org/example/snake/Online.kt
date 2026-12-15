package org.example.snake

import io.ktor.client.HttpClient
import io.ktor.client.plugins.defaultRequest
import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.contentType
import io.ktor.http.isSuccess
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put

object OnlineConfig {
    const val URL = "https://iifarqpetsqvltpgdptm.supabase.co"
    const val KEY = "sb_publishable_icHHzep_LIv5tpnJocK0bQ_foIaYyO4"
}

@Serializable
data class ScoreEntry(val name: String, val score: Int)

class OnlineException(val code: String) : Exception(code)

class Online(
    private val baseUrl: String = OnlineConfig.URL,
    private val key: String = OnlineConfig.KEY,
) {
    val enabled get() = baseUrl.isNotBlank() && key.isNotBlank()

    private val json = Json { ignoreUnknownKeys = true }

    private val client by lazy {
        HttpClient {
            defaultRequest { header("apikey", key) }
        }
    }

    private suspend fun call(fn: String, args: JsonObject): String {
        if (!enabled) throw OnlineException("OFFLINE")
        val res = client.post("$baseUrl/rest/v1/rpc/$fn") {
            contentType(ContentType.Application.Json)
            setBody(args.toString())
        }
        val text = res.bodyAsText()
        if (!res.status.isSuccess()) {
            val message = runCatching {
                json.parseToJsonElement(text).jsonObject["message"]?.jsonPrimitive?.content
            }.getOrNull()
            throw OnlineException(message ?: "HTTP ${res.status.value}")
        }
        return text
    }

    private fun string(text: String): String? =
        if (text.isBlank() || text == "null") null else json.decodeFromString<String>(text)

    suspend fun signUp(name: String, pass: String): String =
        string(call("sign_up", buildJsonObject { put("p_name", name); put("p_pass", pass) }))
            ?: throw OnlineException("NO_TOKEN")

    suspend fun signIn(name: String, pass: String): String =
        string(call("sign_in", buildJsonObject { put("p_name", name); put("p_pass", pass) }))
            ?: throw OnlineException("NO_TOKEN")

    suspend fun signOut(token: String) {
        call("sign_out", buildJsonObject { put("p_token", token) })
    }

    suspend fun deleteAccount(token: String, pass: String) {
        call("delete_account", buildJsonObject { put("p_token", token); put("p_pass", pass) })
    }

    suspend fun whoami(token: String): String? =
        string(call("whoami", buildJsonObject { put("p_token", token) }))

    suspend fun submit(token: String, mode: Mode, score: Int) {
        call("submit_run", buildJsonObject {
            put("p_token", token)
            put("p_mode", mode.id)
            put("p_score", score)
        })
    }

    suspend fun top(mode: Mode, limit: Int = 10): List<ScoreEntry> =
        json.decodeFromString(call("leaderboard", buildJsonObject {
            put("p_mode", mode.id)
            put("p_limit", limit)
        }))

    companion object {
        const val MIN_NAME = 2
        const val MAX_NAME = 12
        const val MIN_PASS = 4
        const val MAX_PASS = 32

        fun cleanName(raw: String) = raw
            .filter { it in 'a'..'z' || it in 'A'..'Z' || it in '0'..'9' || it == '_' || it == '-' }
            .take(MAX_NAME)

        fun cleanPass(raw: String) = raw
            .filter { it.code in 33..126 }
            .take(MAX_PASS)
    }
}
