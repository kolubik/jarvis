package com.jarvis.core.voice

import com.jarvis.core.domain.AudioEnvelope
import com.jarvis.core.domain.AudioSourceKind
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.launch

/**
 * Pure audio engine bridging AudioInputController, AudioOutputController,
 * VoiceActivityDetector, AudioSessionManager, and non-raw AudioEnvelope telemetry.
 */
class VoiceEngine(
    private val audioInput: AudioInputController,
    private val audioOutput: AudioOutputController,
    private val vad: VoiceActivityDetector = VoiceActivityDetector(),
    private val audioSessionManager: AudioSessionManager,
    private val envelopeAnalyzer: AudioEnvelopeAnalyzer = AudioEnvelopeAnalyzer(),
    private val scope: CoroutineScope = CoroutineScope(SupervisorJob()),
) {
    private val outboundPcmChannel = Channel<ByteArray>(
        capacity = 64,
        onBufferOverflow = BufferOverflow.DROP_OLDEST,
    )
    val outboundAudioChunks: Flow<ByteArray> = outboundPcmChannel.receiveAsFlow()

    private val _audioEnvelope = MutableStateFlow(AudioEnvelope.SILENT)
    val audioEnvelope: StateFlow<AudioEnvelope> = _audioEnvelope.asStateFlow()

    private val _speechDetected = MutableStateFlow(false)
    val speechDetected: StateFlow<Boolean> = _speechDetected.asStateFlow()

    private val _bargeInSignals = Channel<Unit>(
        capacity = 8,
        onBufferOverflow = BufferOverflow.DROP_OLDEST,
    )
    val bargeInSignals: Flow<Unit> = _bargeInSignals.receiveAsFlow()

    val isPlaybackActive: StateFlow<Boolean> = audioOutput.isPlaying
    val isCaptureActive: StateFlow<Boolean> = audioInput.isCapturing
    val activeInputFormat: StateFlow<AudioStreamFormat> = audioInput.activeFormat
    val activeOutputRateHz: StateFlow<Int> = audioOutput.activeSampleRateHz

    @Volatile
    private var muted: Boolean = false

    @Volatile
    private var reactivityScale: Float = 1.0f

    private var captureJob: Job? = null

    fun setMuted(isMuted: Boolean) {
        muted = isMuted
        if (isMuted) {
            _speechDetected.value = false
            vad.reset()
            if (!audioOutput.isPlaying.value) {
                _audioEnvelope.value = AudioEnvelope.SILENT
            }
        }
    }

    fun setReactivityScale(scale: Float) {
        reactivityScale = scale.coerceIn(0f, 1.5f)
    }

    suspend fun prepareAudioOutput(): AudioOutputResult {
        audioSessionManager.requestVoiceAudioFocus()
        return audioOutput.preparePlayback(AudioStreamFormat.GEMINI_LIVE_OUTPUT.sampleRateHz)
    }

    suspend fun startCapture(): AudioInputResult {
        if (audioInput.isCapturing.value) {
            return AudioInputResult.Started(audioInput.activeFormat.value)
        }
        audioSessionManager.requestVoiceAudioFocus()
        val result = audioInput.startCapture(AudioStreamFormat.GEMINI_LIVE_INPUT.sampleRateHz)
        if (result is AudioInputResult.Started) {
            startFrameLoop()
        }
        return result
    }

    suspend fun stopCaptureOnly() {
        captureJob?.cancel()
        captureJob = null
        audioInput.stopCapture()
        _speechDetected.value = false
        vad.reset()
        if (!audioOutput.isPlaying.value) {
            _audioEnvelope.value = AudioEnvelope.SILENT
        }
    }

    suspend fun playAssistantAudio(pcmBytes: ByteArray, sampleRateHz: Int) {
        if (pcmBytes.isEmpty()) return
        audioOutput.enqueuePcm16Le(pcmBytes, sampleRateHz)
        _audioEnvelope.value = envelopeAnalyzer.analyzePcm16Le(
            pcmBytes = pcmBytes,
            source = AudioSourceKind.LIVE_VOICE,
            speechActivity = _speechDetected.value,
            playbackActivity = true,
            reactivityScale = reactivityScale,
        )
    }

    suspend fun markAssistantTurnAudioComplete() {
        audioOutput.markTurnDrainComplete()
        if (!audioInput.isCapturing.value || muted) {
            _audioEnvelope.value = AudioEnvelope.SILENT
        }
    }

    suspend fun interruptPlayback() {
        audioOutput.interruptAndClear()
        envelopeAnalyzer.reset()
        _audioEnvelope.value = AudioEnvelope.SILENT
    }

    suspend fun stopAll() {
        captureJob?.cancel()
        captureJob = null
        audioInput.stopCapture()
        audioOutput.interruptAndClear()
        audioOutput.shutdown()
        audioSessionManager.abandonVoiceAudioFocus()
        vad.reset()
        envelopeAnalyzer.reset()
        _speechDetected.value = false
        _audioEnvelope.value = AudioEnvelope.SILENT
        // Drain any buffered outbound PCM chunks so stale audio never leaks into a later session
        while (outboundPcmChannel.tryReceive().isSuccess) {
            // drain
        }
    }

    private fun startFrameLoop() {
        captureJob?.cancel()
        captureJob = scope.launch {
            audioInput.audioFrames.collect { chunk ->
                if (muted) {
                    if (_speechDetected.value) {
                        _speechDetected.value = false
                        vad.reset()
                    }
                    return@collect
                }

                val normalized16k = PcmAudioConverter.normalizeToTargetMonoLe(
                    pcmBytes = chunk.pcm16LeBytes,
                    sourceFormat = chunk.format,
                    targetSampleRateHz = AudioStreamFormat.GEMINI_LIVE_INPUT.sampleRateHz,
                )
                if (normalized16k.isEmpty()) return@collect

                val assistantSpeaking = audioOutput.isPlaying.value
                val vadResult = vad.analyze(normalized16k, isAssistantSpeaking = assistantSpeaking)
                _speechDetected.value = vadResult.isSpeechActive

                if (assistantSpeaking && vadResult.onsetTriggered) {
                    // Local low-latency barge-in immediately interrupts assistant playback
                    interruptPlayback()
                    _bargeInSignals.trySend(Unit)
                }

                if (!assistantSpeaking) {
                    _audioEnvelope.value = envelopeAnalyzer.analyzePcm16Le(
                        pcmBytes = normalized16k,
                        source = AudioSourceKind.LIVE_MIC,
                        speechActivity = vadResult.isSpeechActive,
                        playbackActivity = false,
                        reactivityScale = reactivityScale,
                    )
                }

                outboundPcmChannel.trySend(normalized16k)
            }
        }
    }
}
