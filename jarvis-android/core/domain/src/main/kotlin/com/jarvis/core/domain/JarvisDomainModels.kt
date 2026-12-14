package com.jarvis.core.domain

enum class JarvisDestination(val route: String, val label: String) {
    HOME("home", "Core"),
    ASSISTANT("assistant", "Assistant"),
    MEMORY("memory", "Memory"),
    TOOLS("tools", "Tools"),
    AUTOMATION("automation", "Auto"),
    ACTIVITY("activity", "Activity"),
    SETTINGS("settings", "Settings")
}

enum class RiskTier(val code: String, val label: String) {
    T0("T0", "Read-Only"),
    T1("T1", "Local Safe"),
    T2("T2", "Confirmation Required"),
    T3("T3", "Biometric Critical")
}

enum class ConnectionStatus(val label: String) {
    LIVE_AI_READY("Gemini Gateway Ready"),
    LIVE_VOICE_ACTIVE("Gemini Live Voice Active"),
    STREAMING("Streaming Response"),
    RECONNECTING("Reconnecting Voice Link"),
    UNCONFIGURED("Backend / Dev Key Unset"),
    SIMULATED_READY("Simulated Local Mode"),
    DEGRADED("Gateway Error / Latency"),
    OFFLINE("Disconnected")
}

enum class VoiceInputMode(val label: String) {
    CONTINUOUS("Continuous In-App"),
    PUSH_TO_TALK("Push-to-Talk")
}

data class SystemTelemetrySnapshot(
    val systemHealth: String = "Nominal",
    val aiConnection: ConnectionStatus = ConnectionStatus.SIMULATED_READY,
    val voiceStatus: String = "Standby (Sim)",
    val memoryStatus: String = "Vault Ready (14 items)",
    val securityStatus: String = "Policy T0–T3 Armed",
    val activeQualityTier: QualityTier = QualityTier.HIGH,
    val estimatedFps: Int = 60
)

enum class MessageSender {
    USER,
    JARVIS,
    SYSTEM_TOOL
}

data class AssistantMessage(
    val id: String,
    val sender: MessageSender,
    val content: String,
    val timestampLabel: String,
    val toolTag: String? = null,
    val riskTier: RiskTier? = null,
    val isStreaming: Boolean = false,
    val isError: Boolean = false,
    val modelId: String? = null,
    val totalTokens: Int? = null,
)

enum class MemoryCategory(val label: String) {
    ALL("All"),
    PROFILE("Profile"),
    PREFERENCES("Preferences"),
    PROJECTS("Projects"),
    CONTEXT("Session Context")
}

data class MemoryEntry(
    val id: String,
    val title: String,
    val detail: String,
    val category: MemoryCategory,
    val updatedAt: String,
    val encryptedLocal: Boolean = true
)

enum class ToolCategory(val label: String) {
    SYSTEM_INTENTS("System Intents"),
    TELEMETRY("Device Telemetry"),
    COMMUNICATIONS("Communications"),
    SENSORS_MEDIA("Sensors & Media")
}

data class AndroidToolCapability(
    val id: String,
    val name: String,
    val description: String,
    val category: ToolCategory,
    val riskTier: RiskTier,
    val permissionGranted: Boolean,
    val androidApiNote: String
)

data class AutomationRule(
    val id: String,
    val name: String,
    val triggerSummary: String,
    val actionSummary: String,
    val enabled: Boolean,
    val requiresConfirmation: Boolean,
    val scheduleLabel: String
)

enum class ActivityKind(val label: String) {
    VOICE("Voice"),
    TOOL("Tool"),
    SECURITY("Security"),
    SYSTEM("System")
}

data class ActivityEvent(
    val id: String,
    val title: String,
    val summary: String,
    val kind: ActivityKind,
    val timestamp: String,
    val riskTier: RiskTier? = null,
    val payloadPreview: String
)

data class ConfirmationPrompt(
    val challengeId: String,
    val actionTitle: String,
    val summary: String,
    val targetPackageOrEndpoint: String,
    val riskTier: RiskTier,
    val argsDigestPreview: String
)

enum class ContentLoadState {
    READY,
    LOADING,
    EMPTY,
    ERROR
}

data class JarvisSettings(
    val qualityTier: QualityTier = QualityTier.AUTO,
    val reducedMotion: Boolean = false,
    val audioReactivity: Float = 1.0f,
    val voiceMode: VoiceInputMode = VoiceInputMode.CONTINUOUS,
    val privacyMode: Boolean = false,
    val highContrastHud: Boolean = false
)
