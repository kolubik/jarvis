package com.jarvis.core.voice

import com.jarvis.core.domain.AudioEnvelope
import com.jarvis.core.domain.AudioSourceKind
import kotlin.math.abs
import kotlin.math.sqrt

/**
 * Computes lightweight scalar AudioEnvelope metrics (RMS + low/mid/high bands)
 * for Filament Neural Core synchronization.
 *
 * Raw audio bytes are never retained, transmitted for UI rendering, or persisted.
 */
class AudioEnvelopeAnalyzer {
    private var smoothedRms = 0f
    private var smoothedLow = 0f
    private var smoothedMid = 0f
    private var smoothedHigh = 0f

    fun analyzePcm16Le(
        pcmBytes: ByteArray,
        byteLength: Int = pcmBytes.size,
        source: AudioSourceKind,
        speechActivity: Boolean,
        playbackActivity: Boolean,
        reactivityScale: Float = 1.0f,
    ): AudioEnvelope {
        val samples = PcmAudioConverter.bytesToShortsLe(pcmBytes, byteLength)
        if (samples.isEmpty()) {
            return AudioEnvelope(
                rms = 0f,
                lowBand = 0f,
                midBand = 0f,
                highBand = 0f,
                source = source,
                speechActivity = speechActivity,
                playbackActivity = playbackActivity,
            )
        }

        var sumSq = 0.0
        var lowAccum = 0.0
        var midAccum = 0.0
        var highAccum = 0.0

        var lp = 0.0
        var prev = 0.0
        for (i in samples.indices) {
            val norm = samples[i].toDouble() / 32768.0
            sumSq += norm * norm

            // Simple 1-pole IIR bands for responsive Filament glow without FFT allocation overhead
            lp = lp * 0.85 + norm * 0.15
            val hp = norm - prev
            val bp = norm - lp - hp * 0.35
            prev = norm

            lowAccum += abs(lp)
            midAccum += abs(bp)
            highAccum += abs(hp)
        }

        val scale = reactivityScale.coerceIn(0f, 1.5f)
        val rawRms = (sqrt(sumSq / samples.size).toFloat() * 3.2f * scale).coerceIn(0f, 1f)
        val rawLow = ((lowAccum / samples.size).toFloat() * 4.5f * scale).coerceIn(0f, 1f)
        val rawMid = ((midAccum / samples.size).toFloat() * 4.0f * scale).coerceIn(0f, 1f)
        val rawHigh = ((highAccum / samples.size).toFloat() * 3.5f * scale).coerceIn(0f, 1f)

        // Exponential smoothing (fast attack, smooth release)
        smoothedRms = smooth(smoothedRms, rawRms)
        smoothedLow = smooth(smoothedLow, rawLow)
        smoothedMid = smooth(smoothedMid, rawMid)
        smoothedHigh = smooth(smoothedHigh, rawHigh)

        return AudioEnvelope(
            rms = smoothedRms,
            lowBand = smoothedLow,
            midBand = smoothedMid,
            highBand = smoothedHigh,
            source = source,
            speechActivity = speechActivity,
            playbackActivity = playbackActivity,
        )
    }

    fun reset() {
        smoothedRms = 0f
        smoothedLow = 0f
        smoothedMid = 0f
        smoothedHigh = 0f
    }

    private fun smooth(current: Float, target: Float): Float {
        val alpha = if (target > current) 0.55f else 0.25f
        return (current + (target - current) * alpha).coerceIn(0f, 1f)
    }
}
