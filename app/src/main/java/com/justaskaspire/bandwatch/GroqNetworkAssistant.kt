package com.justaskaspire.bandwatch
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

object GroqNetworkAssistant {
    private const val ENDPOINT = "https://api.groq.com/openai/v1/chat/completions"
    private const val MODEL = "openai/gpt-oss-20b"
    fun ask(apiKey: String, question: String, summary: String): String {
        val c = URL(ENDPOINT).openConnection() as HttpURLConnection
        try {
            c.requestMethod = "POST"; c.connectTimeout = 15000; c.readTimeout = 45000; c.doOutput = true
            c.setRequestProperty("Authorization", "Bearer $apiKey")
            c.setRequestProperty("Content-Type", "application/json; charset=utf-8")
            val system = "You are BandWatch LTE Network Assistant. Explain readings clearly, distinguish evidence from possibilities, never claim certainty about congestion/interference from one metric, never claim to control LTE bands, and say when data is insufficient. Only use supplied aggregate readings."
            val body = JSONObject().put("model", MODEL)
                .put("messages", org.json.JSONArray()
                    .put(JSONObject().put("role", "system").put("content", system))
                    .put(JSONObject().put("role", "user").put("content", "Aggregate network context:\n$summary\n\nQuestion:\n$question")))
                .put("max_completion_tokens", 450).toString()
            c.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
            val code = c.responseCode
            val stream = if (code in 200..299) c.inputStream else c.errorStream
            val response = stream?.bufferedReader()?.use { it.readText() }.orEmpty()
            if (code !in 200..299) {
                val detail = try { JSONObject(response).optJSONObject("error")?.optString("message").orEmpty() } catch (_: Exception) { "" }
                throw IllegalStateException(when (code) {
                    401 -> "Groq rejected the API key. Check it in Settings."
                    429 -> "Groq free-tier rate limit reached. Wait for reset; no paid fallback is used."
                    else -> "Groq request failed (HTTP $code). ${detail.take(150)}"
                })
            }
            return JSONObject(response).optJSONArray("choices")?.optJSONObject(0)
                ?.optJSONObject("message")?.optString("content")?.trim()
                ?.takeIf { it.isNotBlank() } ?: error("Groq returned an empty response.")
        } finally { c.disconnect() }
    }
}