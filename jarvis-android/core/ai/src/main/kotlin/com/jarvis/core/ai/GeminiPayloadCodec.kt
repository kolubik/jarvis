package com.jarvis.core.ai

import org.json.JSONArray
import org.json.JSONObject

data class GeminiParsedChunk(
    val deltaText: String,
    val finishReason: String? = null,
    val usage: AiUsageMetadata? = null,
    val error: AiGatewayError? = null,
)

object GeminiPayloadCodec {

    fun buildGenerateBody(
        request: AiGatewayRequest,
        model: AiModelDescriptor,
    ): String {
        val root = JSONObject()

        if (model.supportsSystemInstruction && request.systemInstruction.isNotBlank()) {
            root.put(
                "systemInstruction",
                JSONObject().put(
                    "parts",
                    JSONArray().put(JSONObject().put("text", request.systemInstruction)),
                ),
            )
        }

        val contentsArray = JSONArray()
        for (msg in request.messages) {
            if (msg.text.isBlank()) continue
            val contentObj = JSONObject()
                .put("role", msg.role.wireValue)
                .put(
                    "parts",
                    JSONArray().put(JSONObject().put("text", msg.text)),
                )
            contentsArray.put(contentObj)
        }
        root.put("contents", contentsArray)

        val genConfig = JSONObject()
        val level = if (request.config.thinkingLevel in model.supportedThinkingLevels) {
            request.config.thinkingLevel
        } else {
            model.defaultThinkingLevel
        }
        genConfig.put(
            "thinkingConfig",
            JSONObject().put("thinkingLevel", level.wireValue),
        )

        if (model.supportsMaxOutputTokens && request.config.maxOutputTokens != null) {
            genConfig.put("maxOutputTokens", request.config.maxOutputTokens)
        }
        root.put("generationConfig", genConfig)

        return root.toString()
    }

    fun parseResponseJson(
        rawJson: String,
        modelId: String,
    ): GeminiParsedChunk {
        val root = JSONObject(rawJson)

        if (root.has("error")) {
            val errObj = root.optJSONObject("error")
            val code = errObj?.optInt("code", 500) ?: 500
            val message = errObj?.optString("message")?.takeIf { it.isNotBlank() }
                ?: "Provider returned error"
            return GeminiParsedChunk(
                deltaText = "",
                error = mapHttpError(code, message, retryAfterSeconds = null, modelId = modelId),
            )
        }

        val usage = root.optJSONObject("usageMetadata")?.let { u ->
            AiUsageMetadata(
                promptTokens = u.optInt("promptTokenCount", 0),
                candidateTokens = u.optInt("candidatesTokenCount", 0),
                totalTokens = u.optInt("totalTokenCount", 0),
            )
        }

        val candidates = root.optJSONArray("candidates")
        if (candidates == null || candidates.length() == 0) {
            return GeminiParsedChunk(deltaText = "", usage = usage)
        }

        val first = candidates.optJSONObject(0) ?: return GeminiParsedChunk(deltaText = "", usage = usage)
        val finishReason = first.optString("finishReason").takeIf { it.isNotBlank() }

        val contentObj = first.optJSONObject("content")
        val parts = contentObj?.optJSONArray("parts")
        val sb = StringBuilder()
        if (parts != null) {
            for (i in 0 until parts.length()) {
                val part = parts.optJSONObject(i) ?: continue
                // Skip internal thought summaries unless explicitly surfaced elsewhere
                if (part.optBoolean("thought", false)) continue
                val text = part.optString("text", "")
                if (text.isNotEmpty()) {
                    sb.append(text)
                }
            }
        }

        val filteredError = if (
            sb.isEmpty() &&
            finishReason != null &&
            finishReason !in setOf("STOP", "MAX_TOKENS")
        ) {
            AiGatewayError.ContentFiltered(reason = finishReason)
        } else {
            null
        }

        return GeminiParsedChunk(
            deltaText = sb.toString(),
            finishReason = finishReason,
            usage = usage,
            error = filteredError,
        )
    }

    fun mapHttpError(
        statusCode: Int,
        rawBody: String?,
        retryAfterSeconds: Int?,
        modelId: String,
    ): AiGatewayError {
        val parsedMsg = extractErrorMessage(rawBody)
        return when (statusCode) {
            400 -> AiGatewayError.InvalidRequest(
                userMessage = parsedMsg ?: "Invalid Gemini request parameters (HTTP 400).",
            )
            401, 403 -> AiGatewayError.Unauthorized(
                userMessage = parsedMsg ?: "Authentication rejected (HTTP $statusCode). Verify backend session or local dev key.",
            )
            404 -> AiGatewayError.ModelNotFound(
                modelId = modelId,
                userMessage = parsedMsg ?: "Model \"$modelId\" not found on endpoint (HTTP 404).",
            )
            429 -> AiGatewayError.RateLimited(
                retryAfterSeconds = retryAfterSeconds,
                userMessage = parsedMsg ?: if (retryAfterSeconds != null) {
                    "Rate limit exceeded (HTTP 429). Retry in ${retryAfterSeconds}s."
                } else {
                    "Rate limit exceeded (HTTP 429). Please wait and retry."
                },
            )
            in 500..599 -> AiGatewayError.ProviderFailure(
                statusCode = statusCode,
                userMessage = parsedMsg ?: "Gemini service temporarily unavailable (HTTP $statusCode).",
            )
            else -> AiGatewayError.ProviderFailure(
                statusCode = statusCode,
                userMessage = parsedMsg ?: "Unexpected HTTP $statusCode from AI endpoint.",
            )
        }
    }

    private fun extractErrorMessage(rawBody: String?): String? {
        if (rawBody.isNullOrBlank()) return null
        return runCatching {
            val obj = JSONObject(rawBody.trim())
            val msg = if (obj.has("error")) {
                obj.optJSONObject("error")?.optString("message")
            } else {
                obj.optString("message")
            }
            msg?.takeIf { it.isNotBlank() }?.let { ConversationContextManager.sanitizeSecrets(it) }
        }.getOrNull()
    }
}
