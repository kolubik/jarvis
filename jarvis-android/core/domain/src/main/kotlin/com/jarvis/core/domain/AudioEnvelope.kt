package com.jarvis.core.domain

enum class AudioSourceKind {
    NONE,
    SIMULATED_MIC,
    SIMULATED_VOICE,
    LIVE_MIC,
    LIVE_VOICE
}

data class AudioEnvelope(
    val rms: Float = 0f,
    val lowBand: Float = 0f,
    val midBand: Float = 0f,
    val highBand: Float = 0f,
    val source: AudioSourceKind = AudioSourceKind.NONE,
    val speechActivity: Boolean = false,
    val playbackActivity: Boolean = false
) {
    companion object {
        val SILENT = AudioEnvelope()
    }
}
