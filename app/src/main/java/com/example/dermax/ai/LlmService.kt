package com.example.dermax.ai

import java.io.IOException
import java.net.HttpURLConnection
import java.net.SocketTimeoutException
import java.net.URL
import java.net.UnknownHostException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

/**
 * Talks to the Groq API (it uses the same format as the OpenAI chat API).
 * It sends: system prompt + the last few chat turns + the new question.
 * It returns the answer text, or a friendly error message.
 *
 * The API key is NOT in this file. It comes from local.properties through BuildConfig
 * (see app/build.gradle.kts), and local.properties is not uploaded to GitHub.
 *
 * Usage:  LlmService(BuildConfig.GROQ_API_KEY, BuildConfig.GROQ_MODEL).reply(...)
 */
class LlmService(
    private val apiKey: String,
    private val model: String
) {
    /** One message of the conversation. */
    data class Turn(val fromUser: Boolean, val text: String)

    sealed class Result {
        data class Success(val text: String) : Result()
        data class Failure(val message: String) : Result()
    }

    val isConfigured: Boolean get() = apiKey.isNotBlank()

    /** Call this from a coroutine. It switches to a background thread by itself. */
    suspend fun reply(
        systemPrompt: String,
        history: List<Turn>,
        userMessage: String
    ): Result = withContext(Dispatchers.IO) {
        if (!isConfigured) {
            return@withContext Result.Failure(MSG_NO_KEY)
        }
        try {
            send(requestJson(systemPrompt, history, userMessage))
        } catch (e: UnknownHostException) {
            Result.Failure(MSG_OFFLINE)
        } catch (e: SocketTimeoutException) {
            Result.Failure(MSG_TIMEOUT)
        } catch (e: IOException) {
            Result.Failure(MSG_OFFLINE)
        } catch (e: Exception) {
            Result.Failure(MSG_GENERIC)
        }
    }

    // ---- Network ----

    private fun send(body: String): Result {
        val url = URL(API_URL)
        val connection = url.openConnection() as HttpURLConnection
        try {
            connection.requestMethod = "POST"
            connection.connectTimeout = 15_000
            connection.readTimeout = 30_000
            connection.doOutput = true
            connection.setRequestProperty("Content-Type", "application/json; charset=utf-8")
            // The key goes in a header, not in the URL, so it does not end up in logs.
            connection.setRequestProperty("Authorization", "Bearer $apiKey")
            connection.setRequestProperty("User-Agent", "DermaX-Android/1.0")
            connection.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }

            val code = connection.responseCode
            val stream = if (code in 200..299) connection.inputStream else connection.errorStream
            val text = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
            return if (code in 200..299) parseReply(text) else Result.Failure(messageForError(code, text))
        } finally {
            connection.disconnect()
        }
    }

    // ---- JSON (public so they can be checked in tests) ----

    /**
     * Builds the request body. Groq calls the AI's side "assistant" and the user's side "user".
     * The system prompt is the first message with role "system".
     * Two messages from the same side in a row are merged so the roles always alternate.
     */
    fun requestJson(systemPrompt: String, history: List<Turn>, userMessage: String): String {
        val turns = mergeSameSide(history + Turn(fromUser = true, text = userMessage))
            .dropWhile { !it.fromUser } // a conversation must start with the user

        val messages = JSONArray()
        messages.put(JSONObject().put("role", "system").put("content", systemPrompt))
        turns.forEach { turn ->
            messages.put(
                JSONObject()
                    .put("role", if (turn.fromUser) "user" else "assistant")
                    .put("content", turn.text)
            )
        }

        val body = JSONObject()
            .put("model", model)
            .put("messages", messages)
            .put("temperature", 0.4)
            // The gpt-oss models "think" first and the thinking also counts as tokens,
            // so the limit is higher than the answer alone needs.
            .put("max_completion_tokens", 1200)

        // Only the gpt-oss models understand this setting; other models would reject it.
        if (model.startsWith("openai/gpt-oss")) body.put("reasoning_effort", "low")

        return body.toString()
    }

    private fun mergeSameSide(turns: List<Turn>): List<Turn> {
        val merged = mutableListOf<Turn>()
        turns.filter { it.text.isNotBlank() }.forEach { turn ->
            val last = merged.lastOrNull()
            if (last != null && last.fromUser == turn.fromUser) {
                merged[merged.lastIndex] = last.copy(text = last.text + "\n" + turn.text)
            } else {
                merged += turn
            }
        }
        return merged
    }

    /** Reads the answer text out of the response. */
    fun parseReply(json: String): Result {
        val root = runCatching { JSONObject(json) }.getOrNull() ?: return Result.Failure(MSG_GENERIC)

        val choice = root.optJSONArray("choices")?.optJSONObject(0)
            ?: return Result.Failure(MSG_GENERIC)

        val answer = choice.optJSONObject("message")?.optString("content").orEmpty().trim()

        if (answer.isNotEmpty()) return Result.Success(answer)
        return Result.Failure(
            if (choice.optString("finish_reason") == "content_filter") MSG_BLOCKED else MSG_GENERIC
        )
    }

    private fun messageForError(code: Int, body: String): String = when {
        code == 401 || code == 403 -> MSG_BAD_KEY
        // Groq answers an unknown or switched-off model with 404 (or 400 "model_decommissioned")
        code == 404 ||
                body.contains("model_not_found", ignoreCase = true) ||
                body.contains("model_decommissioned", ignoreCase = true) -> MSG_BAD_MODEL
        code == 429 -> MSG_RATE_LIMIT
        code in 500..599 -> MSG_SERVER_BUSY
        else -> MSG_GENERIC
    }

    companion object {
        private const val API_URL = "https://api.groq.com/openai/v1/chat/completions"

        const val MSG_NO_KEY =
            "The AI assistant is not set up yet. Add GROQ_API_KEY to local.properties and rebuild the app."
        const val MSG_BAD_KEY = "The AI key was not accepted. Please check GROQ_API_KEY in local.properties."
        const val MSG_BAD_MODEL = "The AI model name was not found. Please check GROQ_MODEL in local.properties."
        const val MSG_RATE_LIMIT = "Too many questions in a short time. Please wait a minute and try again."
        const val MSG_SERVER_BUSY = "The AI service is busy right now. Please try again in a moment."
        const val MSG_OFFLINE = "No internet connection. Please check your connection and try again."
        const val MSG_TIMEOUT = "The AI took too long to answer. Please try again."
        const val MSG_BLOCKED = "I can't answer that one. Try asking about your skin or routine in a different way."
        const val MSG_GENERIC = "Something went wrong. Please try again."
    }
}