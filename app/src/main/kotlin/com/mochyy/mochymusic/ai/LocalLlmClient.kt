package com.mochyy.mochymusic.ai

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URI
import java.net.URL
import java.util.Locale

/**
 * Connects strictly to a local on-device LLM server running on loopback
 * (127.0.0.1 / localhost / ::1), such as Ollama, llama.cpp server, or LocalAI
 * running inside Termux or another local Android app.
 *
 * Refuses non-loopback hosts so user feelings and messages never leave the device.
 */
class LocalLlmClient(
    private val serverUrl: String,
    private val modelName: String,
) : LocalAiEngine {
    override val name: String = if (modelName.isNotBlank()) "Local LLM ($modelName)" else "Local LLM"

    fun isLoopbackUrl(rawUrl: String): Boolean = Companion.isLoopbackUrl(rawUrl)

    override suspend fun analyze(
        userMessage: String,
        previousMood: MoodProfile?,
        hasPreviousTracks: Boolean,
        recentConversation: List<AiChatMessage>,
    ): EmotionAnalysis? = withContext(Dispatchers.IO) {
        val base = normalizedBaseUrl(serverUrl) ?: return@withContext null
        val activeModel = modelName.trim().ifBlank {
            fetchModels(base).firstOrNull() ?: return@withContext null
        }

        // Start with the fast offline analysis so any missing JSON field stays reliable
        val baseline = EmotionMoodEngine.analyze(userMessage, previousMood, hasPreviousTracks, recentConversation)

        val moodList = EmotionMoodEngine.moods.joinToString(", ") { it.id }
        val systemPrompt = """
            You are an empathetic music DJ running locally on the user's phone.
            Understand the user's emotions, how their day went, and what music they need right now.
            Respond with ONLY a single JSON object (no markdown, no extra text):
            {
              "reply": "1-2 warm, concise sentences speaking directly to how they feel",
              "mood_id": "one of: $moodList",
              "action": "SUGGEST or PLAY_NOW or QUEUE or CREATE_PLAYLIST",
              "playlist_title": "short evocative 2-4 word playlist name",
              "search_queries": ["query 1", "query 2", "query 3"]
            }
        """.trimIndent()

        val messages = JSONArray().apply {
            put(JSONObject().put("role", "system").put("content", systemPrompt))
            for (msg in recentConversation.takeLast(4)) {
                val role = if (msg.role == AiChatRole.USER) "user" else "assistant"
                put(JSONObject().put("role", role).put("content", msg.text.take(280)))
            }
            val ctx = buildString {
                if (previousMood != null) append("Previous mood: ${previousMood.id}. ")
                if (hasPreviousTracks) append("There is a previous list of suggested songs. ")
                append("User message: ").append(userMessage)
            }
            put(JSONObject().put("role", "user").put("content", ctx))
        }

        val replyContent = callOpenAiCompatible(base, activeModel, messages)
            ?: callOllamaChat(base, activeModel, messages)
            ?: return@withContext null

        parseJsonResponse(replyContent, baseline, activeModel)
    }

    private fun parseJsonResponse(
        rawContent: String,
        baseline: EmotionAnalysis,
        activeModel: String,
    ): EmotionAnalysis? {
        val cleaned = rawContent.trim()
            .removePrefix("```json")
            .removePrefix("```")
            .removeSuffix("```")
            .trim()
        val start = cleaned.indexOf('{')
        val end = cleaned.lastIndexOf('}')
        if (start < 0 || end <= start) return null

        val json = runCatching { JSONObject(cleaned.substring(start, end + 1)) }.getOrNull()
            ?: return null

        val mood = EmotionMoodEngine.findMoodById(json.optString("mood_id")) ?: baseline.primaryMood
        val action = when (json.optString("action").uppercase(Locale.ROOT).trim()) {
            "PLAY_NOW", "PLAY" -> AiAction.PLAY_NOW
            "QUEUE", "ADD_TO_QUEUE" -> AiAction.QUEUE
            "CREATE_PLAYLIST", "PLAYLIST" -> AiAction.CREATE_PLAYLIST
            "SUGGEST" -> baseline.action // keep explicit user intent if baseline caught play/playlist
            else -> baseline.action
        }
        val playlistTitle = json.optString("playlist_title")
            .trim()
            .takeIf { it.length in 2..48 }
            ?: baseline.requestedPlaylistName
            ?: baseline.suggestedPlaylistTitle
        val queriesArray = json.optJSONArray("search_queries")
        val queries = buildList {
            if (queriesArray != null) {
                for (i in 0 until queriesArray.length()) {
                    val q = queriesArray.optString(i).trim()
                    if (q.length >= 3) add(q)
                }
            }
        }.ifEmpty { baseline.searchQueries }.take(3)

        val reply = json.optString("reply").trim().takeIf { it.length >= 4 }

        return baseline.copy(
            primaryMood = mood,
            action = action,
            suggestedPlaylistTitle = baseline.requestedPlaylistName ?: playlistTitle,
            searchQueries = queries,
            empathyLine = reply ?: baseline.empathyLine,
            customReply = reply,
            engineUsed = "Smart Combine · $activeModel",
        )
    }

    private fun callOpenAiCompatible(base: String, model: String, messages: JSONArray): String? = runCatching {
        val body = JSONObject()
            .put("model", model)
            .put("messages", messages)
            .put("temperature", 0.65)
            .put("stream", false)
            .toString()
        val response = postJson("$base/v1/chat/completions", body, timeoutMs = 20_000) ?: return null
        val json = JSONObject(response)
        json.optJSONArray("choices")
            ?.optJSONObject(0)
            ?.optJSONObject("message")
            ?.optString("content")
            ?.takeIf { it.isNotBlank() }
    }.getOrNull()

    private fun callOllamaChat(base: String, model: String, messages: JSONArray): String? = runCatching {
        val body = JSONObject()
            .put("model", model)
            .put("messages", messages)
            .put("format", "json")
            .put("stream", false)
            .toString()
        val response = postJson("$base/api/chat", body, timeoutMs = 20_000) ?: return null
        val json = JSONObject(response)
        json.optJSONObject("message")
            ?.optString("content")
            ?.takeIf { it.isNotBlank() }
    }.getOrNull()

    private fun postJson(urlStr: String, body: String, timeoutMs: Int): String? {
        val conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = 2_500
            readTimeout = timeoutMs
            doOutput = true
            setRequestProperty("Content-Type", "application/json")
        }
        return try {
            conn.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
            if (conn.responseCode in 200..299) {
                conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
            } else {
                null
            }
        } finally {
            conn.disconnect()
        }
    }

    companion object {
        fun isLoopbackUrl(rawUrl: String): Boolean = normalizedBaseUrl(rawUrl) != null

        fun normalizedBaseUrl(rawUrl: String): String? {
            val trimmed = rawUrl.trim().trimEnd('/')
            if (trimmed.isEmpty()) return null
            val uri = runCatching { URI(trimmed) }.getOrNull() ?: return null
            val scheme = uri.scheme?.lowercase(Locale.ROOT) ?: return null
            if (scheme != "http" && scheme != "https") return null
            val host = uri.host?.lowercase(Locale.ROOT) ?: return null
            if (host != "127.0.0.1" && host != "localhost" && host != "::1" && host != "[::1]") {
                return null
            }
            return trimmed
        }

        suspend fun checkServer(rawUrl: String): LocalServerStatus = withContext(Dispatchers.IO) {
            val base = normalizedBaseUrl(rawUrl)
                ?: return@withContext LocalServerStatus(
                    isReachable = false,
                    message = "For privacy, only on-device addresses (127.0.0.1 or localhost) are allowed.",
                )
            val models = fetchModels(base)
            if (models.isNotEmpty()) {
                LocalServerStatus(
                    isReachable = true,
                    availableModels = models,
                    message = "Connected on-device · ${models.size} model(s) ready",
                )
            } else {
                val pingOk = pingUrl("$base/v1/models") || pingUrl("$base/api/tags")
                if (pingOk) {
                    LocalServerStatus(
                        isReachable = true,
                        message = "Server reachable, but no model names were returned yet.",
                    )
                } else {
                    LocalServerStatus(
                        isReachable = false,
                        message = "No local model server found at $base. Built-in Mood AI is active.",
                    )
                }
            }
        }

        private fun pingUrl(urlStr: String): Boolean = runCatching {
            val conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 1_500
                readTimeout = 2_000
            }
            try {
                conn.responseCode in 200..299
            } finally {
                conn.disconnect()
            }
        }.getOrDefault(false)

        private fun fetchModels(base: String): List<String> {
            // Try Ollama /api/tags
            runCatching {
                val text = getJson("$base/api/tags") ?: return@runCatching
                val arr = JSONObject(text).optJSONArray("models") ?: return@runCatching
                val out = buildList {
                    for (i in 0 until arr.length()) {
                        val name = arr.optJSONObject(i)?.optString("name").orEmpty().trim()
                        if (name.isNotEmpty()) add(name)
                    }
                }
                if (out.isNotEmpty()) return out
            }
            // Try OpenAI-compatible /v1/models (llama.cpp server, LocalAI, etc.)
            runCatching {
                val text = getJson("$base/v1/models") ?: return@runCatching
                val arr = JSONObject(text).optJSONArray("data") ?: return@runCatching
                return buildList {
                    for (i in 0 until arr.length()) {
                        val id = arr.optJSONObject(i)?.optString("id").orEmpty().trim()
                        if (id.isNotEmpty()) add(id)
                    }
                }
            }
            return emptyList()
        }

        private fun getJson(urlStr: String): String? {
            val conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 1_500
                readTimeout = 2_500
            }
            return try {
                if (conn.responseCode in 200..299) {
                    conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
                } else {
                    null
                }
            } finally {
                conn.disconnect()
            }
        }
    }
}
