package org.example.snake

import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.plugins.defaultRequest
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.parameter
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.http.ContentType
import io.ktor.http.contentType
import io.ktor.http.isSuccess
import io.ktor.serialization.kotlinx.json.json
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

object LeaderboardConfig {
    const val URL = "https://iifarqpetsqvltpgdptm.supabase.co"
    const val KEY = "sb_publishable_icHHzep_LIv5tpnJocK0bQ_foIaYyO4"
}

@Serializable
data class ScoreEntry(val name: String, val score: Int)

class Leaderboard(
    private val baseUrl: String = LeaderboardConfig.URL,
    private val key: String = LeaderboardConfig.KEY,
) {
    val enabled get() = baseUrl.isNotBlank() && key.isNotBlank()

    private val client by lazy {
        HttpClient {
            install(ContentNegotiation) { json(Json { ignoreUnknownKeys = true }) }
            defaultRequest { header("apikey", key) }
        }
    }

    suspend fun top(limit: Int = 10): List<ScoreEntry> {
        if (!enabled) return emptyList()
        val res = client.get("$baseUrl/rest/v1/scores") {
            parameter("select", "name,score")
            parameter("order", "score.desc,created_at.asc")
            parameter("limit", limit)
        }
        check(res.status.isSuccess()) { "HTTP ${res.status.value}" }
        return res.body()
    }

    suspend fun submit(entry: ScoreEntry) {
        if (!enabled) return
        val res = client.post("$baseUrl/rest/v1/scores") {
            contentType(ContentType.Application.Json)
            header("Prefer", "return=minimal")
            setBody(entry)
        }
        check(res.status.isSuccess()) { "HTTP ${res.status.value}" }
    }

    companion object {
        const val MAX_NAME = 12

        fun cleanName(raw: String) = raw
            .filter { it in 'a'..'z' || it in 'A'..'Z' || it in '0'..'9' || it == '_' || it == '-' }
            .take(MAX_NAME)
    }
}
