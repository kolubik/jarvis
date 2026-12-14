package com.jarvis.core.voice

import kotlin.math.sqrt

data class VadAnalysisResult(
    val rmsNormalized: Float,
    val isSpeechActive: Boolean,
    val onsetTriggered: Boolean,
    val offsetTriggered: Boolean,
)

/**
 * Local adaptive Voice Activity Detector (VAD) operating on 16-bit PCM frames.
 * Used for:
 *  - UI speech activity telemetry
 *  - Low-latency barge-in interruption trigger while JARVIS is speaking
 *  - Local silence gating if needed without persisting any audio
 */
class VoiceActivityDetector(
    private val baseSpeechThreshold: Float = 0.025f,
    private val bargeInMultiplier: Float = 1.9f,
    private val onsetFramesRequired: Int = 2,
    private val hangoverFrames: Int = 14,
) {
    private var noiseFloor = 0.008f
    private var consecutiveSpeechFrames = 0
    private var silenceFramesAfterSpeech = 0
    private var currentlySpeaking = false

    fun analyze(
        pcm16LeBytes: ByteArray,
        byteLength: Int = pcm16LeBytes.size,
        isAssistantSpeaking: Boolean = false,
    ): VadAnalysisResult {
        val samples = PcmAudioConverter.bytesToShortsLe(pcm16LeBytes, byteLength)
        if (samples.isEmpty()) {
            return VadAnalysisResult(0f, currentlySpeaking, onsetTriggered = false, offsetTriggered = false)
        }

        var sumSq = 0.0
        for (s in samples) {
            val v = s.toDouble() / 32768.0
            sumSq += v * v
        }
        val rms = sqrt(sumSq / samples.size).toFloat()

        // Raise threshold during assistant playback to avoid self-echo false barge-in
        val dynamicThreshold = maxOf(
            baseSpeechThreshold,
            noiseFloor * 2.6f,
        ) * if (isAssistantSpeaking) bargeInMultiplier else 1.0f

        val frameAboveThreshold = rms >= dynamicThreshold
        if (!frameAboveThreshold && !currentlySpeaking) {
            // Adapt noise floor slowly during silence
            noiseFloor = (noiseFloor * 0.94f + rms * 0.06f).coerceIn(0.003f, 0.06f)
        }

        var onset = false
        var offset = false

        if (frameAboveThreshold) {
            silenceFramesAfterSpeech = 0
            consecutiveSpeechFrames++
            if (!currentlySpeaking && consecutiveSpeechFrames >= onsetFramesRequired) {
                currentlySpeaking = true
                onset = true
            }
        } else {
            consecutiveSpeechFrames = 0
            if (currentlySpeaking) {
                silenceFramesAfterSpeech++
                if (silenceFramesAfterSpeech >= hangoverFrames) {
                    currentlySpeaking = false
                    offset = true
                }
            }
        }

        return VadAnalysisResult(
            rmsNormalized = rms.coerceIn(0f, 1f),
            isSpeechActive = currentlySpeaking,
            onsetTriggered = onset,
            offsetTriggered = offset,
        )
    }

    fun reset() {
        noiseFloor = 0.008f
        consecutiveSpeechFrames = 0
        silenceFramesAfterSpeech = 0
        currentlySpeaking = false
    }
}
