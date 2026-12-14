package com.jarvis.app.voice

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import com.jarvis.core.voice.AudioOutputController
import com.jarvis.core.voice.AudioOutputResult
import com.jarvis.core.voice.AudioStreamFormat
import com.jarvis.core.voice.PcmAudioConverter
import com.jarvis.core.voice.VoiceError
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.concurrent.atomic.AtomicInteger

/**
 * Streaming AudioTrack MODE_STREAM controller supporting 24 kHz Gemini Live output
 * with automatic fallback resampling, bounded jitter queue, immediate barge-in flush,
 * and clean shutdown.
 */
class AndroidAudioOutputController(
    private val scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.IO),
) : AudioOutputController {

    private sealed interface PlaybackCmd {
        data class Chunk(val pcmBytes: ByteArray, val sampleRateHz: Int, val generation: Int) : PlaybackCmd
        data class EndTurn(val generation: Int) : PlaybackCmd
    }

    private val mutex = Mutex()
    private val playbackGeneration = AtomicInteger(0)

    private val _isPlaying = MutableStateFlow(false)
    override val isPlaying: StateFlow<Boolean> = _isPlaying.asStateFlow()

    private val _activeSampleRateHz = MutableStateFlow(AudioStreamFormat.GEMINI_LIVE_OUTPUT.sampleRateHz)
    override val activeSampleRateHz: StateFlow<Int> = _activeSampleRateHz.asStateFlow()

    private var audioTrack: AudioTrack? = null
    private var commandChannel = Channel<PlaybackCmd>(
        capacity = 512,
        onBufferOverflow = BufferOverflow.DROP_OLDEST,
    )
    private var writerJob: Job? = null

    override suspend fun preparePlayback(preferredSampleRateHz: Int): AudioOutputResult = mutex.withLock {
        if (audioTrack != null && audioTrack?.state == AudioTrack.STATE_INITIALIZED) {
            return AudioOutputResult.Started(_activeSampleRateHz.value)
        }

        val candidateRates = listOf(preferredSampleRateHz, 24_000, 48_000, 44_100).distinct()
        var track: AudioTrack? = null
        var chosenRate = preferredSampleRateHz

        for (rate in candidateRates) {
            val minBuf = AudioTrack.getMinBufferSize(
                rate,
                AudioFormat.CHANNEL_OUT_MONO,
                AudioFormat.ENCODING_PCM_16BIT,
            )
            if (minBuf <= 0) continue

            val bufferBytes = maxOf(minBuf * 3, (rate * 2 * 160) / 1000)
            val built = runCatching {
                AudioTrack.Builder()
                    .setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_ASSISTANT)
                            .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                            .build(),
                    )
                    .setAudioFormat(
                        AudioFormat.Builder()
                            .setSampleRate(rate)
                            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                            .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                            .build(),
                    )
                    .setBufferSizeInBytes(bufferBytes)
                    .setTransferMode(AudioTrack.MODE_STREAM)
                    .build()
            }.getOrNull()

            if (built != null && built.state == AudioTrack.STATE_INITIALIZED) {
                track = built
                chosenRate = rate
                break
            } else {
                runCatching { built?.release() }
            }
        }

        if (track == null) {
            return AudioOutputResult.Failed(VoiceError.OutputUnavailable())
        }

        audioTrack = track
        _activeSampleRateHz.value = chosenRate
        runCatching { track.play() }
        startWriterLoop(track, chosenRate)
        return AudioOutputResult.Started(chosenRate)
    }

    override suspend fun enqueuePcm16Le(pcmBytes: ByteArray, sampleRateHz: Int) {
        if (pcmBytes.isEmpty()) return
        if (audioTrack == null) {
            val prep = preparePlayback(sampleRateHz)
            if (prep is AudioOutputResult.Failed) return
        }
        val gen = playbackGeneration.get()
        _isPlaying.value = true
        commandChannel.trySend(PlaybackCmd.Chunk(pcmBytes, sampleRateHz, gen))
    }

    override suspend fun markTurnDrainComplete() {
        commandChannel.trySend(PlaybackCmd.EndTurn(playbackGeneration.get()))
    }

    override suspend fun interruptAndClear(): Unit = mutex.withLock {
        playbackGeneration.incrementAndGet()
        _isPlaying.value = false
        while (commandChannel.tryReceive().isSuccess) {
            // drop queued unplayed audio immediately
        }
        audioTrack?.let { track ->
            runCatching {
                track.pause()
                track.flush()
                track.play()
            }
        }
    }

    override suspend fun shutdown(): Unit = mutex.withLock {
        playbackGeneration.incrementAndGet()
        _isPlaying.value = false
        writerJob?.cancel()
        writerJob = null
        while (commandChannel.tryReceive().isSuccess) {
            // drain
        }
        audioTrack?.let { track ->
            runCatching { track.pause() }
            runCatching { track.flush() }
            runCatching { track.stop() }
            runCatching { track.release() }
        }
        audioTrack = null
    }

    private fun startWriterLoop(track: AudioTrack, hardwareRateHz: Int) {
        writerJob?.cancel()
        writerJob = scope.launch {
            for (cmd in commandChannel) {
                if (!isActive) break
                val currentGen = playbackGeneration.get()
                when (cmd) {
                    is PlaybackCmd.Chunk -> {
                        if (cmd.generation != currentGen) continue
                        val payload = if (cmd.sampleRateHz != hardwareRateHz) {
                            val samples = PcmAudioConverter.bytesToShortsLe(cmd.pcmBytes)
                            val resampled = PcmAudioConverter.resampleMono(samples, cmd.sampleRateHz, hardwareRateHz)
                            PcmAudioConverter.shortsToBytesLe(resampled)
                        } else {
                            cmd.pcmBytes
                        }

                        var offset = 0
                        while (offset < payload.size && isActive && playbackGeneration.get() == cmd.generation) {
                            val written = runCatching {
                                track.write(payload, offset, payload.size - offset, AudioTrack.WRITE_BLOCKING)
                            }.getOrDefault(-1)
                            if (written <= 0) break
                            offset += written
                        }
                    }

                    is PlaybackCmd.EndTurn -> {
                        if (cmd.generation == playbackGeneration.get() && commandChannel.isEmpty) {
                            _isPlaying.value = false
                        }
                    }
                }
            }
        }
    }
}
