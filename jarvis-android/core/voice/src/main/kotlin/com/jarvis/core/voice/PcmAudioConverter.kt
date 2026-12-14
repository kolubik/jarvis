package com.jarvis.core.voice

import java.util.Base64
import kotlin.math.roundToInt

/**
 * Pure Kotlin PCM 16-bit little-endian conversion, channel downmixing,
 * and linear resampling utility supporting non-uniform Android hardware audio configurations.
 */
object PcmAudioConverter {

    fun bytesToShortsLe(pcmBytes: ByteArray, length: Int = pcmBytes.size): ShortArray {
        val safeLen = length.coerceAtMost(pcmBytes.size) and 0x7FFFFFFE
        val count = safeLen / 2
        val out = ShortArray(count)
        for (i in 0 until count) {
            val lo = pcmBytes[i * 2].toInt() and 0xFF
            val hi = pcmBytes[i * 2 + 1].toInt()
            out[i] = ((hi shl 8) or lo).toShort()
        }
        return out
    }

    fun shortsToBytesLe(samples: ShortArray, count: Int = samples.size): ByteArray {
        val safeCount = count.coerceAtMost(samples.size)
        val out = ByteArray(safeCount * 2)
        for (i in 0 until safeCount) {
            val s = samples[i].toInt()
            out[i * 2] = (s and 0xFF).toByte()
            out[i * 2 + 1] = ((s shr 8) and 0xFF).toByte()
        }
        return out
    }

    fun downmixToMono(samples: ShortArray, channelCount: Int): ShortArray {
        if (channelCount <= 1) return samples
        val frames = samples.size / channelCount
        val mono = ShortArray(frames)
        for (f in 0 until frames) {
            var sum = 0
            val base = f * channelCount
            for (c in 0 until channelCount) {
                sum += samples[base + c].toInt()
            }
            mono[f] = (sum / channelCount).coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
        }
        return mono
    }

    fun resampleMono(
        monoSamples: ShortArray,
        sourceRateHz: Int,
        targetRateHz: Int,
    ): ShortArray {
        if (monoSamples.isEmpty() || sourceRateHz <= 0 || targetRateHz <= 0 || sourceRateHz == targetRateHz) {
            return monoSamples
        }
        if (monoSamples.size == 1) {
            val targetCount = ((monoSamples.size.toDouble() * targetRateHz) / sourceRateHz).roundToInt().coerceAtLeast(1)
            return ShortArray(targetCount) { monoSamples[0] }
        }
        val ratio = sourceRateHz.toDouble() / targetRateHz.toDouble()
        val outLen = ((monoSamples.size.toDouble() * targetRateHz) / sourceRateHz).roundToInt().coerceAtLeast(1)
        val out = ShortArray(outLen)
        val lastIndex = monoSamples.size - 1
        for (i in 0 until outLen) {
            val srcPos = i * ratio
            val idx0 = srcPos.toInt().coerceIn(0, lastIndex)
            val idx1 = (idx0 + 1).coerceAtMost(lastIndex)
            val frac = srcPos - idx0
            val sample = monoSamples[idx0] + (monoSamples[idx1] - monoSamples[idx0]) * frac
            out[i] = sample.roundToInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
        }
        return out
    }

    /**
     * Converts captured device PCM 16-bit LE audio (any supported sampleRate/channelCount)
     * into Gemini Live canonical 16 kHz mono 16-bit LE PCM bytes.
     */
    fun normalizeToTargetMonoLe(
        pcmBytes: ByteArray,
        byteLength: Int = pcmBytes.size,
        sourceFormat: AudioStreamFormat,
        targetSampleRateHz: Int = AudioStreamFormat.GEMINI_LIVE_INPUT.sampleRateHz,
    ): ByteArray {
        if (byteLength <= 1) return ByteArray(0)
        if (sourceFormat.channelCount == 1 && sourceFormat.sampleRateHz == targetSampleRateHz) {
            return if (byteLength == pcmBytes.size) pcmBytes else pcmBytes.copyOf(byteLength and 0x7FFFFFFE)
        }
        val rawShorts = bytesToShortsLe(pcmBytes, byteLength)
        val mono = downmixToMono(rawShorts, sourceFormat.channelCount)
        val resampled = resampleMono(mono, sourceFormat.sampleRateHz, targetSampleRateHz)
        return shortsToBytesLe(resampled)
    }

    fun encodeBase64(bytes: ByteArray): String = Base64.getEncoder().encodeToString(bytes)

    fun decodeBase64(encoded: String): ByteArray = Base64.getDecoder().decode(encoded)

    /**
     * Parses rate from mimeType strings such as "audio/pcm;rate=24000".
     */
    fun parseSampleRateFromMimeType(mimeType: String?, defaultRateHz: Int = 24_000): Int {
        if (mimeType.isNullOrBlank()) return defaultRateHz
        val match = Regex("""rate=(\d+)""", RegexOption.IGNORE_CASE).find(mimeType) ?: return defaultRateHz
        return match.groupValues[1].toIntOrNull()?.takeIf { it in 8_000..96_000 } ?: defaultRateHz
    }
}
