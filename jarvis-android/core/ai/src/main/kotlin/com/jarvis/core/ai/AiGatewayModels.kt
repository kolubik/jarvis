package com.jarvis.core.ai

enum class AiProviderType(val displayName: String) {
    GEMINI_BACKEND_GATEWAY("Backend-Mediated Gemini Gateway"),
    GEMINI_DIRECT_DEV("Direct Gemini v1beta (Local Dev Only)"),
}

enum class ThinkingLevelOption(val wireValue: String, val label: String) {
    MINIMAL("MINIMAL", "Minimal"),
    LOW("LOW", "Low"),
    MEDIUM("MEDIUM", "Medium"),
    HIGH("HIGH", "High"),
    XHIGH("XHIGH", "XHigh"),
}

data class AiModelDescriptor(
    val id: String,
    val displayName: String,
    val tierLabel: String,
    val supportsStreaming: Boolean,
    val supportsSystemInstruction: Boolean,
    val supportedThinkingLevels: List<ThinkingLevelOption>,
    val defaultThinkingLevel: ThinkingLevelOption,
    val supportsMaxOutputTokens: Boolean,
    val maxContextTurns: Int,
    val notes: String,
)

data class AiGenerationConfig(
    val modelId: String = GeminiModelCatalog.DEFAULT_MODEL_ID,
    val thinkingLevel: ThinkingLevelOption = ThinkingLevelOption.LOW,
    val streamingEnabled: Boolean = true,
    val maxOutputTokens: Int? = null,
    val timeoutMs: Long = 30_000L,
)

enum class AiMessageRole(val wireValue: String) {
    USER("user"),
    MODEL("model"),
}

data class AiConversationMessage(
    val role: AiMessageRole,
    val text: String,
    val timestampEpochMs: Long = System.currentTimeMillis(),
)

data class AiUsageMetadata(
    val promptTokens: Int = 0,
    val candidateTokens: Int = 0,
    val totalTokens: Int = 0,
)

sealed interface AiStreamEvent {
    data class Delta(val textChunk: String) : AiStreamEvent
    data class Completed(
        val fullText: String,
        val finishReason: String? = null,
        val usage: AiUsageMetadata? = null,
    ) : AiStreamEvent
}

data class AiGatewayRequest(
    val systemInstruction: String,
    val messages: List<AiConversationMessage>,
    val config: AiGenerationConfig,
)

sealed class AiGatewayError(
    open val userMessage: String,
    open val retryable: Boolean,
) {
    data object EmptyPrompt : AiGatewayError(
        userMessage = "Enter a message before sending.",
        retryable = false,
    )

    data class Unconfigured(
        override val userMessage: String = "Configure a backend gateway URL or local debug credential in local.properties before sending live requests.",
    ) : AiGatewayError(userMessage = userMessage, retryable = false)

    data class Unauthorized(
        override val userMessage: String = "Authentication failed. Check your backend token or local development Gemini API key.",
    ) : AiGatewayError(userMessage = userMessage, retryable = false)

    data class RateLimited(
        val retryAfterSeconds: Int? = null,
        override val userMessage: String = if (retryAfterSeconds != null) {
            "Rate limit exceeded. Retry in ${retryAfterSeconds}s."
        } else {
            "Rate limit exceeded (HTTP 429). Please wait and retry."
        },
    ) : AiGatewayError(userMessage = userMessage, retryable = true)

    data class Timeout(
        override val userMessage: String = "Request timed out waiting for Gemini response.",
    ) : AiGatewayError(userMessage = userMessage, retryable = true)

    data class NetworkFailure(
        override val userMessage: String = "Network connection failed. Check connectivity and retry.",
    ) : AiGatewayError(userMessage = userMessage, retryable = true)

    data class ModelNotFound(
        val modelId: String,
        override val userMessage: String = "Model \"$modelId\" is unavailable or unsupported on the active endpoint.",
    ) : AiGatewayError(userMessage = userMessage, retryable = false)

    data class InvalidRequest(
        override val userMessage: String = "The model rejected the request parameters.",
    ) : AiGatewayError(userMessage = userMessage, retryable = false)

    data class ContentFiltered(
        val reason: String,
        override val userMessage: String = "Response halted by model safety policy ($reason).",
    ) : AiGatewayError(userMessage = userMessage, retryable = false)

    data class ProviderFailure(
        val statusCode: Int? = null,
        override val userMessage: String = "AI provider returned an unexpected error${statusCode?.let { " (HTTP $it)" } ?: ""}.",
    ) : AiGatewayError(userMessage = userMessage, retryable = true)

    data object Cancelled : AiGatewayError(
        userMessage = "Generation cancelled.",
        retryable = false,
    )
}

class AiGatewayException(
    val error: AiGatewayError,
    cause: Throwable? = null,
) : RuntimeException(error.userMessage, cause)

data class AiTransportConfig(
    val backendBaseUrl: String = "",
    val backendBearerToken: String = "",
    val localDevApiKey: String = "",
    val directEndpointBaseUrl: String = "https://generativelanguage.googleapis.com",
) {
    val activeMode: AiProviderType
        get() = if (backendBaseUrl.isNotBlank()) {
            AiProviderType.GEMINI_BACKEND_GATEWAY
        } else {
            AiProviderType.GEMINI_DIRECT_DEV
        }

    fun isConfigured(): Boolean = when (activeMode) {
        AiProviderType.GEMINI_BACKEND_GATEWAY -> backendBaseUrl.isNotBlank()
        AiProviderType.GEMINI_DIRECT_DEV -> localDevApiKey.isNotBlank()
    }

    fun redactedSummary(): String = when (activeMode) {
        AiProviderType.GEMINI_BACKEND_GATEWAY ->
            "Backend Gateway (${backendBaseUrl.trimEnd('/')}) • Bearer ${if (backendBearerToken.isNotBlank()) "set" else "none"}"
        AiProviderType.GEMINI_DIRECT_DEV ->
            if (localDevApiKey.isNotBlank()) "Local Dev Direct v1beta (key configured)" else "Unconfigured (no backend URL or debug key)"
    }
}

object GeminiModelCatalog {
    const val DEFAULT_MODEL_ID = "gemini-4-hydrogen"

    val MODELS: List<AiModelDescriptor> = listOf(
        AiModelDescriptor(
            id = "gemini-4-hydrogen",
            displayName = "Gemini 4 Hydrogen",
            tierLabel = "Fast Text & Reasoning",
            supportsStreaming = true,
            supportsSystemInstruction = true,
            supportedThinkingLevels = listOf(
                ThinkingLevelOption.LOW,
                ThinkingLevelOption.MEDIUM,
                ThinkingLevelOption.HIGH,
                ThinkingLevelOption.XHIGH,
            ),
            defaultThinkingLevel = ThinkingLevelOption.LOW,
            supportsMaxOutputTokens = true,
            maxContextTurns = 16,
            notes = "Default low-latency model. Supports thinkingLevel LOW–XHIGH and SSE streaming.",
        ),
        AiModelDescriptor(
            id = "gemini-4-neon",
            displayName = "Gemini 4 Neon",
            tierLabel = "Complex Reasoning & Code",
            supportsStreaming = true,
            supportsSystemInstruction = true,
            supportedThinkingLevels = listOf(
                ThinkingLevelOption.LOW,
                ThinkingLevelOption.MEDIUM,
                ThinkingLevelOption.HIGH,
                ThinkingLevelOption.XHIGH,
            ),
            defaultThinkingLevel = ThinkingLevelOption.MEDIUM,
            supportsMaxOutputTokens = true,
            maxContextTurns = 16,
            notes = "Complex text, coding, and STEM reasoning. Supports thinkingLevel LOW–XHIGH.",
        ),
        AiModelDescriptor(
            id = "gemini-4-carbon",
            displayName = "Gemini 4 Carbon",
            tierLabel = "Deep Architecture & Audit",
            supportsStreaming = true,
            supportsSystemInstruction = true,
            supportedThinkingLevels = listOf(
                ThinkingLevelOption.LOW,
                ThinkingLevelOption.MEDIUM,
                ThinkingLevelOption.HIGH,
            ),
            defaultThinkingLevel = ThinkingLevelOption.MEDIUM,
            supportsMaxOutputTokens = true,
            maxContextTurns = 12,
            notes = "Deep reasoning tier. Supports thinkingLevel LOW–HIGH (XHIGH unsupported).",
        ),
        AiModelDescriptor(
            id = "gemini-3.5-flash-lite",
            displayName = "Gemini 3.5 Flash Lite",
            tierLabel = "Lightweight High-Throughput",
            supportsStreaming = true,
            supportsSystemInstruction = true,
            supportedThinkingLevels = listOf(
                ThinkingLevelOption.MINIMAL,
                ThinkingLevelOption.LOW,
                ThinkingLevelOption.MEDIUM,
                ThinkingLevelOption.HIGH,
            ),
            defaultThinkingLevel = ThinkingLevelOption.MINIMAL,
            supportsMaxOutputTokens = true,
            maxContextTurns = 16,
            notes = "Lightweight model supporting MINIMAL thinking for fastest turns.",
        ),
    )

    fun findById(modelId: String): AiModelDescriptor =
        MODELS.firstOrNull { it.id == modelId } ?: MODELS.first()
}
