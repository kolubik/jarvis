package com.jarvis.core.voice

import kotlinx.coroutines.flow.StateFlow

sealed interface AudioOutputResult {
    data class Started(val hardwareRateHz: Int) : AudioOutputResult
    data class Failed(val error: VoiceError) : AudioOutputResult
}

/**
 * Abstraction for streaming PCM playback (implemented on Android via AudioTrack MODE_STREAM).
 */
interface AudioOutputController {
    val isPlaying: StateFlow<Boolean>
    val activeSampleRateHz: StateFlow<Int>

    suspend fun preparePlayback(preferredSampleRateHz: Int = AudioStreamFormat.GEMINI_LIVE_OUTPUT.sampleRateHz): AudioOutputResult
    suspend fun enqueuePcm16Le(pcmBytes: ByteArray, sampleRateHz: Int = AudioStreamFormat.GEMINI_LIVE_OUTPUT.sampleRateHz)
    suspend fun markTurnDrainComplete()
    suspend fun interruptAndClear()
    suspend fun shutdown()
}
