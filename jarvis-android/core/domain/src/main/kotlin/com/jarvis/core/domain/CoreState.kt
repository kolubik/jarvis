package com.jarvis.core.domain

/**
 * Single source of truth for JARVIS operational & Neural Core visual states.
 */
enum class CoreState(
    val displayLabel: String,
    val statusSubtitle: String
) {
    IDLE("STANDBY", "Neural Core nominal • Awaiting command"),
    LISTENING("LISTENING", "Microphone acoustic capture active"),
    THINKING("THINKING", "Gemini reasoning pipeline active"),
    SPEAKING("SPEAKING", "Vocal response audio streaming"),
    EXECUTING("EXECUTING", "Synchronized tool execution sequence"),
    CONFIRMATION("CONFIRMATION", "Action verification required"),
    OFFLINE("OFFLINE", "Network link unavailable • Local cache only"),
    ERROR("ERROR", "Subsystem or transport fault detected"),
    MUTED("MUTED", "Microphone input inhibited")
}
