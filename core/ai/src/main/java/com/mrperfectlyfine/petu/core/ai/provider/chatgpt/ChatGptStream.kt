package com.mrperfectlyfine.petu.core.ai.provider.chatgpt

import kotlinx.serialization.json.*

/** Incremental SSE decoder. Neither deltas nor [DONE] authorize a durable result:
 * only the terminal Responses completion event does. */
internal class ChatGptStream {
    private val line = StringBuilder()
    private val data = StringBuilder()
    private val text = StringBuilder()
    private var carriageReturn = false
    var completed = false
        private set

    fun feed(chunk: String) {
        for (char in chunk) {
            if (completed) break
            if (char == '\n' && carriageReturn) { carriageReturn = false; continue }
            carriageReturn = char == '\r'
            if (char == '\r' || char == '\n') {
                acceptLine(line.toString())
                line.setLength(0)
            } else {
                if (line.length >= MAX_EVENT) throw ChatGptException("ChatGPT returned an oversized response.")
                line.append(char)
            }
        }
    }

    fun finish(): String {
        if (!completed) {
            if (line.isNotEmpty()) acceptLine(line.toString())
            dispatch()
        }
        if (!completed) throw ChatGptException("ChatGPT stopped before completing the analysis. Please retry.", 503)
        if (text.isBlank()) throw ChatGptException("ChatGPT returned an empty analysis. Please retry.", 503)
        return text.toString()
    }

    private fun acceptLine(value: String) {
        if (value.isEmpty()) { dispatch(); return }
        if (value.startsWith("data:")) {
            val content = value.removePrefix("data:").removePrefix(" ")
            if (data.length + content.length + 1 > MAX_EVENT) throw ChatGptException("ChatGPT returned an oversized response.")
            if (data.isNotEmpty()) data.append('\n')
            data.append(content)
        }
    }

    private fun dispatch() {
        val value = data.toString()
        data.setLength(0)
        if (value.isEmpty() || value == "[DONE]") return
        val event = try { Json.parseToJsonElement(value).jsonObject } catch (_: Exception) {
            throw ChatGptException("ChatGPT returned an invalid response stream. Please retry.", 503)
        }
        when (event.string("type")) {
            "response.output_text.delta" -> {
                val delta = event.string("delta") ?: throw ChatGptException("ChatGPT returned an invalid response stream.")
                if (text.length + delta.length > MAX_TEXT) throw ChatGptException("ChatGPT returned an oversized analysis.")
                text.append(delta)
            }
            "response.failed", "error" -> {
                val error = event["error"] as? JsonObject
                    ?: (event["response"] as? JsonObject)?.get("error") as? JsonObject
                throw ChatGptAccountRepository.remoteError(503, error?.string("code") ?: event.string("code"))
            }
            "response.incomplete" -> throw ChatGptException("ChatGPT stopped before completing the analysis. Please retry.", 503)
            "response.completed" -> {
                val response = event["response"] as? JsonObject
                if (response?.string("status")?.let { it != "completed" } == true)
                    throw ChatGptException("ChatGPT stopped before completing the analysis. Please retry.", 503)
                completed = true
            }
        }
    }

    private companion object {
        const val MAX_EVENT = 4 * 1024 * 1024
        const val MAX_TEXT = 16 * 1024 * 1024
    }
}
