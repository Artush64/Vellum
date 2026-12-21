package com.designviewer.app.android

import com.designviewer.app.model.AiAssistantProvider
import com.designviewer.app.model.AppLanguage
import com.designviewer.app.model.AppSettings
import com.designviewer.app.model.AssistantMessage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URL

/**
 * Optional Bring-Your-Own-Key (BYOK) cloud or local-LAN LLM client supporting Gemini API
 * and OpenAI-compatible endpoints (OpenAI, Ollama, LM Studio, OpenRouter).
 * Defaults to offline operation and always returns graceful Result failures so the
 * caller falls back seamlessly to ProjectAssistantEngine.answerOffline().
 */
object ProjectAiCloudClient {

    suspend fun askCloudAssistant(
        settings: AppSettings,
        contextBriefing: String,
        history: List<AssistantMessage>,
        userQuery: String,
        language: AppLanguage
    ): Result<Pair<String, String>> = withContext(Dispatchers.IO) {
        val provider = settings.aiProvider
        val apiKey = settings.aiApiKey.trim()
        val endpoint = settings.aiCustomEndpoint.trim()
        val model = settings.aiModelName.trim().ifBlank {
            if (provider == AiAssistantProvider.GEMINI) "gemini-4-hydrogen" else "gpt-4o-mini"
        }

        if (provider == AiAssistantProvider.OFFLINE_LOCAL) {
            return@withContext Result.failure(IllegalStateException("Offline mode active"))
        }
        if (provider == AiAssistantProvider.GEMINI && apiKey.isBlank()) {
            return@withContext Result.failure(IllegalStateException("Missing Gemini API key"))
        }
        if (provider == AiAssistantProvider.OPENAI_COMPATIBLE && apiKey.isBlank() && endpoint.isBlank()) {
            return@withContext Result.failure(IllegalStateException("Missing API key or custom endpoint"))
        }

        val langInstruction = if (language == AppLanguage.NL) {
            "Antwoord helder en beknopt in het Nederlands (architectuur- en ontwerpterminologie)."
        } else {
            "Answer clearly and concisely in English (architecture and design terminology)."
        }

        val systemPrompt = buildString {
            appendLine("You are Vellum Project AI, an expert architectural & design reviewer embedded in an offline tablet CAD/design viewer.")
            appendLine(langInstruction)
            appendLine("Use ONLY facts from the live document inspection below; do not invent dimensions or hidden layers.")
            appendLine()
            appendLine(contextBriefing)
        }

        return@withContext runCatching {
            when (provider) {
                AiAssistantProvider.GEMINI -> callGemini(apiKey, model, systemPrompt, history, userQuery)
                AiAssistantProvider.OPENAI_COMPATIBLE -> callOpenAiCompatible(endpoint, apiKey, model, systemPrompt, history, userQuery)
                AiAssistantProvider.OFFLINE_LOCAL -> error("Offline")
            }
        }
    }

    private fun callGemini(
        apiKey: String,
        model: String,
        systemPrompt: String,
        history: List<AssistantMessage>,
        userQuery: String
    ): Pair<String, String> {
        val cleanModel = model.removePrefix("models/")
        require(Regex("^[a-zA-Z0-9._-]+$").matches(cleanModel)) { "Invalid Gemini model identifier" }
        val url = URL("https://generativelanguage.googleapis.com/v1beta/models/$cleanModel:generateContent")

        val contents = JSONArray()
        for (msg in history.takeLast(6)) {
            contents.put(
                JSONObject().apply {
                    put("role", if (msg.isUser) "user" else "model")
                    put("parts", JSONArray().put(JSONObject().put("text", msg.text)))
                }
            )
        }
        contents.put(
            JSONObject().apply {
                put("role", "user")
                put("parts", JSONArray().put(JSONObject().put("text", userQuery)))
            }
        )

        val payload = JSONObject().apply {
            put(
                "system_instruction",
                JSONObject().put("parts", JSONArray().put(JSONObject().put("text", systemPrompt)))
            )
            put("contents", contents)
            put(
                "generationConfig",
                JSONObject().apply {
                    put("temperature", 0.3)
                    put("maxOutputTokens", 700)
                }
            )
        }

        val responseStr = postJson(url, payload.toString(), headers = mapOf("x-goog-api-key" to apiKey))
        val root = JSONObject(responseStr)
        val candidates = root.optJSONArray("candidates") ?: error("Empty Gemini response")
        val first = candidates.optJSONObject(0) ?: error("No Gemini candidate")
        val parts = first.optJSONObject("content")?.optJSONArray("parts") ?: error("Missing content parts")
        val text = buildString {
            for (i in 0 until parts.length()) {
                val partText = parts.optJSONObject(i)?.optString("text").orEmpty()
                if (partText.isNotEmpty()) append(partText)
            }
        }.trim()
        if (text.isBlank()) error("Blank Gemini answer")
        return text to "Gemini"
    }

    private fun callOpenAiCompatible(
        customEndpoint: String,
        apiKey: String,
        model: String,
        systemPrompt: String,
        history: List<AssistantMessage>,
        userQuery: String
    ): Pair<String, String> {
        val resolvedUrl = if (customEndpoint.isNotBlank()) {
            val trimmed = customEndpoint.trimEnd('/')
            val candidate = if (trimmed.endsWith("/chat/completions") || trimmed.endsWith("/completions")) trimmed
            else "$trimmed/v1/chat/completions"
            val parsed = URL(candidate)
            val scheme = parsed.protocol.lowercase()
            require(scheme == "https" || (scheme == "http" && VellumBridgeClient.isAllowedLocalHost(parsed.host, allowLoopback = true))) {
                "Remote custom AI endpoints must use HTTPS"
            }
            candidate
        } else {
            "https://api.openai.com/v1/chat/completions"
        }

        val messages = JSONArray().apply {
            put(JSONObject().apply {
                put("role", "system")
                put("content", systemPrompt)
            })
            for (msg in history.takeLast(6)) {
                put(JSONObject().apply {
                    put("role", if (msg.isUser) "user" else "assistant")
                    put("content", msg.text)
                })
            }
            put(JSONObject().apply {
                put("role", "user")
                put("content", userQuery)
            })
        }

        val payload = JSONObject().apply {
            put("model", model)
            put("messages", messages)
            put("temperature", 0.3)
            put("max_tokens", 700)
        }

        val headers = if (apiKey.isNotBlank()) {
            mapOf("Authorization" to "Bearer $apiKey")
        } else {
            emptyMap()
        }

        val responseStr = postJson(URL(resolvedUrl), payload.toString(), headers)
        val root = JSONObject(responseStr)
        val choices = root.optJSONArray("choices") ?: error("Missing choices")
        val first = choices.optJSONObject(0) ?: error("Empty choices")
        val text = first.optJSONObject("message")?.optString("content")?.trim().orEmpty()
        if (text.isBlank()) error("Blank response")
        val badge = if (customEndpoint.isBlank()) "OpenAI" else "Custom AI"
        return text to badge
    }

    private fun postJson(
        url: URL,
        body: String,
        headers: Map<String, String>
    ): String {
        val scheme = url.protocol.lowercase()
        require(url.userInfo == null) { "Endpoint URL must not contain embedded credentials" }
        require(scheme == "https" || (scheme == "http" && VellumBridgeClient.isAllowedLocalHost(url.host, allowLoopback = true))) {
            "Cleartext HTTP is only allowed for local LAN endpoints"
        }
        val conn = (url.openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            instanceFollowRedirects = false
            connectTimeout = 15_000
            readTimeout = 25_000
            doOutput = true
            setRequestProperty("Content-Type", "application/json; charset=utf-8")
            setRequestProperty("Accept", "application/json")
            headers.forEach { (k, v) -> setRequestProperty(k, v) }
        }
        try {
            OutputStreamWriter(conn.outputStream, Charsets.UTF_8).use { writer ->
                writer.write(body)
                writer.flush()
            }
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val responseText = if (stream != null) {
                readBoundedUtf8(stream, MAX_AI_RESPONSE_BYTES)
            } else {
                ""
            }
            if (code !in 200..299) {
                error("HTTP $code: ${responseText.take(220)}")
            }
            return responseText
        } finally {
            conn.disconnect()
        }
    }

    private const val MAX_AI_RESPONSE_BYTES = 2 * 1024 * 1024

    private fun readBoundedUtf8(stream: java.io.InputStream, maxBytes: Int): String {
        val out = java.io.ByteArrayOutputStream()
        val buf = ByteArray(8192)
        while (true) {
            val n = stream.read(buf)
            if (n < 0) break
            if (n == 0) continue
            require(out.size() + n <= maxBytes) { "AI response exceeds size limit" }
            out.write(buf, 0, n)
        }
        return String(out.toByteArray(), Charsets.UTF_8)
    }
}
