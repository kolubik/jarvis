package com.jarvis.core.voice

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow

data class AudioCaptureChunk(
    val pcm16LeBytes: ByteArray,
    val format: AudioStreamFormat,
    val timestampEpochMs: Long = System.currentTimeMillis(),
)

sealed interface AudioInputResult {
    data class Started(val hardwareFormat: AudioStreamFormat) : AudioInputResult
    data class Failed(val error: VoiceError) : AudioInputResult
}

/**
 * Abstraction for platform microphone audio capture (implemented on Android via AudioRecord).
 * Emits normalized 16-bit PCM little-endian chunks without assuming fixed hardware rates.
 */
interface AudioInputController {
    val isCapturing: StateFlow<Boolean>
    val activeFormat: StateFlow<AudioStreamFormat>
    val audioFrames: Flow<AudioCaptureChunk>

    suspend fun startCapture(preferredRateHz: Int = AudioStreamFormat.GEMINI_LIVE_INPUT.sampleRateHz): AudioInputResult
    suspend fun stopCapture()
}
