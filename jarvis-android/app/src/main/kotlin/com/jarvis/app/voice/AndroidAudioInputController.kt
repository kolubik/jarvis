package com.jarvis.app.voice

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.media.audiofx.AcousticEchoCanceler
import android.media.audiofx.NoiseSuppressor
import androidx.core.content.ContextCompat
import com.jarvis.core.voice.AudioCaptureChunk
import com.jarvis.core.voice.AudioInputController
import com.jarvis.core.voice.AudioInputResult
import com.jarvis.core.voice.AudioStreamFormat
import com.jarvis.core.voice.VoiceError
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Android AudioRecord microphone capture controller with hardware capability probing
 * (handles devices that restrict 16 kHz mono directly by capturing at supported rates
 * and letting VoiceEngine/PcmAudioConverter downsample cleanly to 16 kHz mono PCM).
 */
class AndroidAudioInputController(
    private val context: Context,
    private val scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.IO),
) : AudioInputController {

    private val mutex = Mutex()

    private val _isCapturing = MutableStateFlow(false)
    override val isCapturing: StateFlow<Boolean> = _isCapturing.asStateFlow()

    private val _activeFormat = MutableStateFlow(AudioStreamFormat.GEMINI_LIVE_INPUT)
    override val activeFormat: StateFlow<AudioStreamFormat> = _activeFormat.asStateFlow()

    private val _audioFrames = MutableSharedFlow<AudioCaptureChunk>(
        replay = 0,
        extraBufferCapacity = 64,
        onBufferOverflow = BufferOverflow.DROP_OLDEST,
    )
    override val audioFrames: Flow<AudioCaptureChunk> = _audioFrames.asSharedFlow()

    private var audioRecord: AudioRecord? = null
    private var echoCanceler: AcousticEchoCanceler? = null
    private var noiseSuppressor: NoiseSuppressor? = null
    private var readJob: Job? = null

    @SuppressLint("MissingPermission")
    override suspend fun startCapture(preferredRateHz: Int): AudioInputResult = mutex.withLock {
        if (_isCapturing.value && audioRecord != null) {
            return AudioInputResult.Started(_activeFormat.value)
        }

        val granted = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.RECORD_AUDIO,
        ) == PackageManager.PERMISSION_GRANTED
        if (!granted) {
            return AudioInputResult.Failed(VoiceError.PermissionDenied)
        }

        val candidateRates = listOf(preferredRateHz, 16_000, 48_000, 44_100, 24_000).distinct()
        val candidateChannels = listOf(
            AudioFormat.CHANNEL_IN_MONO to 1,
            AudioFormat.CHANNEL_IN_STEREO to 2,
        )
        val candidateSources = listOf(
            MediaRecorder.AudioSource.VOICE_COMMUNICATION,
            MediaRecorder.AudioSource.MIC,
        )

        var openedRecord: AudioRecord? = null
        var resolvedFormat: AudioStreamFormat? = null
        var resolvedReadSizeBytes = 0

        outer@ for (source in candidateSources) {
            for ((channelMask, channelCount) in candidateChannels) {
                for (rate in candidateRates) {
                    val minBuf = AudioRecord.getMinBufferSize(
                        rate,
                        channelMask,
                        AudioFormat.ENCODING_PCM_16BIT,
                    )
                    if (minBuf <= 0) continue

                    // 40ms frame buffer at target hardware configuration, minimum 2x system minBufferSize
                    val frameBytes40ms = (rate * channelCount * 2 * 40) / 1000
                    val bufferSize = maxOf(minBuf * 2, frameBytes40ms * 4)

                    val recorder = runCatching {
                        AudioRecord(
                            source,
                            rate,
                            channelMask,
                            AudioFormat.ENCODING_PCM_16BIT,
                            bufferSize,
                        )
                    }.getOrNull()

                    if (recorder != null && recorder.state == AudioRecord.STATE_INITIALIZED) {
                        openedRecord = recorder
                        resolvedFormat = AudioStreamFormat(
                            sampleRateHz = rate,
                            channelCount = channelCount,
                            bitsPerSample = 16,
                        )
                        resolvedReadSizeBytes = frameBytes40ms.coerceAtLeast(640)
                        break@outer
                    } else {
                        runCatching { recorder?.release() }
                    }
                }
            }
        }

        if (openedRecord == null || resolvedFormat == null) {
            return AudioInputResult.Failed(
                VoiceError.MicrophoneUnavailable(
                    "No compatible AudioRecord configuration could be initialized on this device.",
                ),
            )
        }

        return try {
            attachPreprocessors(openedRecord.audioSessionId)
            openedRecord.startRecording()
            if (openedRecord.recordingState != AudioRecord.RECORDSTATE_RECORDING) {
                releaseHardwareLocked(openedRecord)
                AudioInputResult.Failed(
                    VoiceError.MicrophoneUnavailable("Microphone is currently busy or blocked by system privacy toggle."),
                )
            } else {
                audioRecord = openedRecord
                _activeFormat.value = resolvedFormat
                _isCapturing.value = true
                startReaderLoop(openedRecord, resolvedFormat, resolvedReadSizeBytes)
                AudioInputResult.Started(resolvedFormat)
            }
        } catch (_: SecurityException) {
            releaseHardwareLocked(openedRecord)
            AudioInputResult.Failed(VoiceError.PermissionDenied)
        } catch (t: Throwable) {
            releaseHardwareLocked(openedRecord)
            AudioInputResult.Failed(
                VoiceError.MicrophoneUnavailable(t.message ?: "Failed to start AudioRecord."),
            )
        }
    }

    override suspend fun stopCapture(): Unit = mutex.withLock {
        _isCapturing.value = false
        readJob?.cancel()
        readJob = null
        releaseHardwareLocked(audioRecord)
        audioRecord = null
    }

    private fun startReaderLoop(
        recorder: AudioRecord,
        format: AudioStreamFormat,
        chunkSizeBytes: Int,
    ) {
        readJob?.cancel()
        readJob = scope.launch {
            val readBuffer = ByteArray(chunkSizeBytes)
            while (isActive && _isCapturing.value) {
                val readCount = runCatching {
                    recorder.read(readBuffer, 0, readBuffer.size, AudioRecord.READ_BLOCKING)
                }.getOrDefault(-1)

                if (readCount > 0) {
                    _audioFrames.tryEmit(
                        AudioCaptureChunk(
                            pcm16LeBytes = readBuffer.copyOf(readCount),
                            format = format,
                        ),
                    )
                } else if (readCount < 0) {
                    _isCapturing.value = false
                    break
                }
            }
        }
    }

    private fun attachPreprocessors(sessionId: Int) {
        runCatching {
            if (AcousticEchoCanceler.isAvailable()) {
                echoCanceler = AcousticEchoCanceler.create(sessionId)?.apply { enabled = true }
            }
        }
        runCatching {
            if (NoiseSuppressor.isAvailable()) {
                noiseSuppressor = NoiseSuppressor.create(sessionId)?.apply { enabled = true }
            }
        }
    }

    private fun releaseHardwareLocked(recorder: AudioRecord?) {
        runCatching { echoCanceler?.release() }
        echoCanceler = null
        runCatching { noiseSuppressor?.release() }
        noiseSuppressor = null
        if (recorder != null) {
            runCatching {
                if (recorder.recordingState == AudioRecord.RECORDSTATE_RECORDING) {
                    recorder.stop()
                }
            }
            runCatching { recorder.release() }
        }
    }
}
