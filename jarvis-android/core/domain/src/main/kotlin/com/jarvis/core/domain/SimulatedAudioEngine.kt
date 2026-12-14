package com.jarvis.core.domain

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin

/**
 * Pure Kotlin deterministic audio-envelope generator used in Phase 1.1
 * before real Gemini Live PCM capture/playback is integrated.
 */
object SimulatedAudioEngine {

    fun sampleEnvelope(
        state: CoreState,
        elapsedSeconds: Double,
        reactivityScale: Float
    ): AudioEnvelope {
        val scale = reactivityScale.coerceIn(0f, 1.5f)
        return when (state) {
            CoreState.SPEAKING -> {
                val syllabic = 0.5f + 0.5f * sin(elapsedSeconds * 2.0 * PI * 3.4).toFloat()
                val cadence = 0.65f + 0.35f * sin(elapsedSeconds * 2.0 * PI * 0.9).toFloat()
                val low = (0.30f + 0.55f * syllabic * cadence) * scale
                val mid = (0.35f + 0.60f * abs(sin(elapsedSeconds * 11.2)).toFloat() * cadence) * scale
                val high = (0.20f + 0.45f * abs(sin(elapsedSeconds * 19.7)).toFloat()) * scale
                val rms = ((low * 0.4f) + (mid * 0.4f) + (high * 0.2f)).coerceIn(0f, 1f)
                AudioEnvelope(
                    rms = rms,
                    lowBand = low.coerceIn(0f, 1f),
                    midBand = mid.coerceIn(0f, 1f),
                    highBand = high.coerceIn(0f, 1f),
                    source = AudioSourceKind.SIMULATED_VOICE
                )
            }

            CoreState.LISTENING -> {
                val pulse = 0.45f + 0.55f * abs(sin(elapsedSeconds * 4.8)).toFloat()
                val low = (0.25f + 0.45f * pulse) * scale
                val mid = (0.22f + 0.40f * abs(sin(elapsedSeconds * 7.1)).toFloat()) * scale
                val high = (0.12f + 0.25f * abs(sin(elapsedSeconds * 13.0)).toFloat()) * scale
                AudioEnvelope(
                    rms = (0.30f + 0.45f * pulse).coerceIn(0f, 1f) * scale.coerceAtMost(1f),
                    lowBand = low.coerceIn(0f, 1f),
                    midBand = mid.coerceIn(0f, 1f),
                    highBand = high.coerceIn(0f, 1f),
                    source = AudioSourceKind.SIMULATED_MIC
                )
            }

            CoreState.THINKING -> {
                val wave = 0.35f + 0.25f * sin(elapsedSeconds * 6.0).toFloat()
                AudioEnvelope(
                    rms = (wave * scale).coerceIn(0f, 1f),
                    lowBand = (wave * 0.8f).coerceIn(0f, 1f),
                    midBand = (wave * 1.1f).coerceIn(0f, 1f),
                    highBand = (wave * 0.9f).coerceIn(0f, 1f),
                    source = AudioSourceKind.NONE
                )
            }

            CoreState.EXECUTING -> {
                val step = if (((elapsedSeconds * 2.0).toInt() % 2) == 0) 0.45f else 0.20f
                AudioEnvelope(
                    rms = step * scale.coerceAtMost(1f),
                    lowBand = step,
                    midBand = step * 0.8f,
                    highBand = step * 0.6f,
                    source = AudioSourceKind.NONE
                )
            }

            else -> AudioEnvelope.SILENT
        }
    }
}
