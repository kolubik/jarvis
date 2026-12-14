package com.jarvis.core.voice

import com.jarvis.core.ai.ConversationContextManager

enum class LiveThinkingLevel(val wireValue: String, val label: String) {
    MINIMAL("MINIMAL", "Minimal (Fast)"),
    LOW("LOW", "Low"),
    MEDIUM("MEDIUM", "Medium"),
    HIGH("HIGH", "High"),
}

data class LiveModelSpec(
    val id: String,
    val displayName: String,
    val supportsThinking: Boolean,
    val defaultThinkingLevel: LiveThinkingLevel,
    val supportedThinkingLevels: List<LiveThinkingLevel>,
    val inputSampleRateHz: Int = 16_000,
    val outputSampleRateHz: Int = 24_000,
)

object GeminiLiveCatalog {
    const val DEFAULT_LIVE_MODEL_ID = "gemini-4-live"
    const val DEFAULT_VOICE_NAME = "Zephyr"

    val LIVE_MODELS: List<LiveModelSpec> = listOf(
        LiveModelSpec(
            id = "gemini-4-live",
            displayName = "Gemini 4 Live",
            supportsThinking = true,
            defaultThinkingLevel = LiveThinkingLevel.MINIMAL,
            supportedThinkingLevels = listOf(
                LiveThinkingLevel.MINIMAL,
                LiveThinkingLevel.LOW,
                LiveThinkingLevel.MEDIUM,
                LiveThinkingLevel.HIGH,
            ),
        ),
    )

    val PRESET_VOICES: List<String> = listOf(
        "Zephyr",
        "Puck",
        "Charon",
        "Kore",
        "Fenrir",
        "Aoede",
    )

    fun findModel(id: String): LiveModelSpec =
        LIVE_MODELS.firstOrNull { it.id == id } ?: LIVE_MODELS.first()
}

data class AudioStreamFormat(
    val sampleRateHz: Int,
    val channelCount: Int = 1,
    val bitsPerSample: Int = 16,
) {
    val bytesPerSample: Int get() = bitsPerSample / 8
    val bytesPerSecond: Int get() = sampleRateHz * channelCount * bytesPerSample

    companion object {
        val GEMINI_LIVE_INPUT = AudioStreamFormat(sampleRateHz = 16_000, channelCount = 1, bitsPerSample = 16)
        val GEMINI_LIVE_OUTPUT = AudioStreamFormat(sampleRateHz = 24_000, channelCount = 1, bitsPerSample = 16)
    }
}

enum class VoiceSessionState(val label: String) {
    IDLE("Standby"),
    REQUESTING_PERMISSION("Permission Required"),
    CONNECTING("Connecting Live"),
    LISTENING("Listening"),
    THINKING("Processing"),
    SPEAKING("Speaking"),
    MUTED("Mic Muted"),
    RECONNECTING("Reconnecting"),
    STOPPING("Stopping"),
    ERROR("Fault"),
}

enum class VoicePermissionStatus(val label: String) {
    UNKNOWN("Unchecked"),
    GRANTED("Microphone Granted"),
    DENIED_CAN_RETRY("Permission Needed"),
    PERMANENTLY_DENIED("Permission Denied in Settings"),
}

enum class LiveAuthMode(val displayName: String) {
    EPHEMERAL_TOKEN_BACKEND("Backend Ephemeral Token -> BidiGenerateContentConstrained"),
    BACKEND_WEBSOCKET_RELAY("Backend-Mediated Live WebSocket Proxy"),
    LOCAL_DEV_DIRECT("Debug-Only Direct BidiGenerateContent"),
    UNCONFIGURED("Unconfigured"),
}

data class LiveAuthConfig(
    val backendBaseUrl: String = "",
    val backendBearerToken: String = "",
    val backendLiveWsUrl: String = "",
    val localDevApiKey: String = "",
    val directWsBaseUrl: String = "wss://generativelanguage.googleapis.com",
) {
    val activeMode: LiveAuthMode
        get() = when {
            backendLiveWsUrl.isNotBlank() -> LiveAuthMode.BACKEND_WEBSOCKET_RELAY
            backendBaseUrl.isNotBlank() -> LiveAuthMode.EPHEMERAL_TOKEN_BACKEND
            localDevApiKey.isNotBlank() -> LiveAuthMode.LOCAL_DEV_DIRECT
            else -> LiveAuthMode.UNCONFIGURED
        }

    fun isConfigured(): Boolean = activeMode != LiveAuthMode.UNCONFIGURED

    fun redactedSummary(): String = when (activeMode) {
        LiveAuthMode.BACKEND_WEBSOCKET_RELAY ->
            "Backend Live WS Relay (${backendLiveWsUrl.substringBefore("?")})"
        LiveAuthMode.EPHEMERAL_TOKEN_BACKEND ->
            "Ephemeral Token (${backendBaseUrl.trimEnd('/')}/v1/live/token)"
        LiveAuthMode.LOCAL_DEV_DIRECT ->
            "Debug Direct BidiGenerateContent (key set)"
        LiveAuthMode.UNCONFIGURED ->
            "Unconfigured (set JARVIS_AI_BACKEND_URL / JARVIS_LIVE_WS_URL or debug key)"
    }
}

data class EphemeralLiveToken(
    val token: String,
    val expiresAtEpochMs: Long,
    val newSessionExpireTimeEpochMs: Long = expiresAtEpochMs,
    val wsEndpointOverride: String? = null,
) {
    fun isExpiredOrExpiring(nowEpochMs: Long, refreshMarginMs: Long = 20_000L): Boolean =
        token.isBlank() || (nowEpochMs + refreshMarginMs) >= expiresAtEpochMs
}

data class LiveSessionConfig(
    val modelId: String = GeminiLiveCatalog.DEFAULT_LIVE_MODEL_ID,
    val voiceName: String = GeminiLiveCatalog.DEFAULT_VOICE_NAME,
    val thinkingLevel: LiveThinkingLevel = LiveThinkingLevel.MINIMAL,
    val systemInstruction: String = DEFAULT_VOICE_SYSTEM_INSTRUCTION,
    val continuousMode: Boolean = true,
    val enableInputTranscription: Boolean = true,
    val enableOutputTranscription: Boolean = true,
    val enableInterruptions: Boolean = true,
) {
    companion object {
        const val DEFAULT_VOICE_SYSTEM_INSTRUCTION =
            "You are J.A.R.V.I.S., an intelligent real-time voice engineering assistant on Android. " +
                "Respond clearly, concisely, and naturally in the user's language (English, Russian, or mixed speech). " +
                "Never fabricate device actions that were not executed."
    }
}

sealed class VoiceError(
    open val userMessage: String,
    open val retryable: Boolean,
) {
    data object PermissionDenied : VoiceError(
        userMessage = "Microphone permission is required for real-time voice interaction.",
        retryable = true,
    )

    data class MicrophoneUnavailable(
        override val userMessage: String = "Microphone hardware could not be initialized or is in use by another app.",
    ) : VoiceError(userMessage = userMessage, retryable = true)

    data class OutputUnavailable(
        override val userMessage: String = "Audio output track could not be initialized on this device.",
    ) : VoiceError(userMessage = userMessage, retryable = true)

    data class Unconfigured(
        override val userMessage: String = "Configure a backend Live gateway URL or debug credential before starting Gemini Live voice.",
    ) : VoiceError(userMessage = userMessage, retryable = false)

    data class AuthenticationFailed(
        override val userMessage: String = "Live session authentication failed or ephemeral credential rejected.",
    ) : VoiceError(userMessage = userMessage, retryable = false)

    data class SessionExpired(
        override val userMessage: String = "Gemini Live session expired.",
    ) : VoiceError(userMessage = userMessage, retryable = true)

    data class NetworkDisconnected(
        override val userMessage: String = "Live WebSocket connection lost. Check connectivity and reconnect.",
    ) : VoiceError(userMessage = userMessage, retryable = true)

    data class ProtocolError(
        val code: Int? = null,
        override val userMessage: String = "Gemini Live session rejected configuration${code?.let { " (code $it)" } ?: ""}.",
    ) : VoiceError(userMessage = userMessage, retryable = false)

    fun sanitizedMessage(): String = ConversationContextManager.sanitizeSecrets(userMessage)
}

data class VoiceUiTelemetry(
    val sessionState: VoiceSessionState = VoiceSessionState.IDLE,
    val authMode: LiveAuthMode = LiveAuthMode.UNCONFIGURED,
    val authSummary: String = "",
    val modelId: String = GeminiLiveCatalog.DEFAULT_LIVE_MODEL_ID,
    val voiceName: String = GeminiLiveCatalog.DEFAULT_VOICE_NAME,
    val thinkingLevel: LiveThinkingLevel = LiveThinkingLevel.MINIMAL,
    val permissionStatus: VoicePermissionStatus = VoicePermissionStatus.UNKNOWN,
    val isSessionActive: Boolean = false,
    val isMuted: Boolean = false,
    val isPushToTalkPressed: Boolean = false,
    val speechDetected: Boolean = false,
    val playbackActive: Boolean = false,
    val inputRateHz: Int = 16_000,
    val outputRateHz: Int = 24_000,
    val reconnectAttempt: Int = 0,
    val tokenExpiresAtEpochMs: Long? = null,
    val resumptionHandlePresent: Boolean = false,
    val interimInputTranscript: String = "",
    val lastError: VoiceError? = null,
)
