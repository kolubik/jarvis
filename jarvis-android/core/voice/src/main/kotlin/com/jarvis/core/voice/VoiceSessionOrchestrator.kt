package com.jarvis.core.voice

import com.jarvis.core.domain.AudioEnvelope
import com.jarvis.core.domain.CoreState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.json.JSONObject
import java.util.concurrent.atomic.AtomicBoolean

sealed interface VoiceTranscriptEvent {
    data class UserSpeech(val text: String, val isInterim: Boolean) : VoiceTranscriptEvent
    data class AssistantSpeech(val text: String) : VoiceTranscriptEvent
    data class SystemNotice(val message: String, val isError: Boolean = false) : VoiceTranscriptEvent
}

fun interface LiveToolDispatcher {
    suspend fun dispatch(call: LiveToolCall): JSONObject
}

/**
 * Coordinates the full bidirectional Gemini Live conversation lifecycle:
 *  - Permission checking & rationale surfacing
 *  - Continuous in-app vs Push-to-Talk session orchestration
 *  - Streaming outbound 16kHz PCM & inbound 24kHz PCM playback
 *  - Barge-in / playback interruption
 *  - Session expiration / goAway / bounded automatic reconnection with resumption handles
 *  - Synchronized CoreState + VoiceUiTelemetry + non-raw AudioEnvelope state
 */
class VoiceSessionOrchestrator(
    private val voiceEngine: VoiceEngine,
    private val liveProvider: GeminiLiveProvider,
    private val audioSessionManager: AudioSessionManager,
    private val authConfigProvider: () -> LiveAuthConfig,
    private val toolDispatcher: LiveToolDispatcher = LiveToolDispatcher { call ->
        JSONObject().put("status", "deferred").put("tool", call.name)
    },
    private val maxReconnectAttempts: Int = 3,
    private val reconnectBaseDelayMs: Long = 600L,
    private val scope: CoroutineScope = CoroutineScope(SupervisorJob()),
) {
    private val _telemetry = MutableStateFlow(
        VoiceUiTelemetry(
            authMode = authConfigProvider().activeMode,
            authSummary = authConfigProvider().redactedSummary(),
            permissionStatus = audioSessionManager.permissionStatus.value,
        ),
    )
    val telemetry: StateFlow<VoiceUiTelemetry> = _telemetry.asStateFlow()

    private val _coreState = MutableStateFlow(CoreState.IDLE)
    val coreState: StateFlow<CoreState> = _coreState.asStateFlow()

    val audioEnvelope: StateFlow<AudioEnvelope> = voiceEngine.audioEnvelope

    private val _transcriptEvents = MutableSharedFlow<VoiceTranscriptEvent>(
        replay = 0,
        extraBufferCapacity = 64,
        onBufferOverflow = BufferOverflow.DROP_OLDEST,
    )
    val transcriptEvents: Flow<VoiceTranscriptEvent> = _transcriptEvents.asSharedFlow()

    private var sessionConfig: LiveSessionConfig = LiveSessionConfig()
    private var tools: List<LiveFunctionDeclaration> = emptyList()

    private var outboundPumpJob: Job? = null
    private var providerEventsJob: Job? = null
    private var stateSyncJob: Job? = null
    private var reconnectJob: Job? = null

    private val sessionRequestedActive = AtomicBoolean(false)

    init {
        stateSyncJob = scope.launch {
            launch {
                audioSessionManager.permissionStatus.collect { perm ->
                    _telemetry.update { it.copy(permissionStatus = perm) }
                }
            }
            launch {
                voiceEngine.speechDetected.collect { speaking ->
                    _telemetry.update { it.copy(speechDetected = speaking) }
                }
            }
            launch {
                voiceEngine.isPlaybackActive.collect { playing ->
                    _telemetry.update { it.copy(playbackActive = playing) }
                }
            }
            launch {
                voiceEngine.activeInputFormat.collect { fmt ->
                    _telemetry.update { it.copy(inputRateHz = fmt.sampleRateHz) }
                }
            }
            launch {
                voiceEngine.activeOutputRateHz.collect { rate ->
                    _telemetry.update { it.copy(outputRateHz = rate) }
                }
            }
            launch {
                liveProvider.currentToken.collect { tok ->
                    _telemetry.update { it.copy(tokenExpiresAtEpochMs = tok?.expiresAtEpochMs) }
                }
            }
            launch {
                liveProvider.resumptionHandle.collect { handle ->
                    _telemetry.update { it.copy(resumptionHandlePresent = !handle.isNullOrBlank()) }
                }
            }
            launch {
                voiceEngine.bargeInSignals.collect {
                    if (sessionRequestedActive.get() && _telemetry.value.sessionState == VoiceSessionState.SPEAKING) {
                        transitionState(
                            sessionState = if (_telemetry.value.isMuted) VoiceSessionState.MUTED else VoiceSessionState.LISTENING,
                            coreState = if (_telemetry.value.isMuted) CoreState.MUTED else CoreState.LISTENING,
                        )
                    }
                }
            }
        }
    }

    fun updateConfig(transform: (LiveSessionConfig) -> LiveSessionConfig) {
        sessionConfig = transform(sessionConfig)
        _telemetry.update {
            it.copy(
                modelId = sessionConfig.modelId,
                voiceName = sessionConfig.voiceName,
                thinkingLevel = sessionConfig.thinkingLevel,
            )
        }
    }

    fun setAudioReactivityScale(scale: Float) {
        voiceEngine.setReactivityScale(scale)
    }

    fun updatePermissionResult(granted: Boolean, shouldShowRationale: Boolean) {
        audioSessionManager.updatePermissionResult(granted, shouldShowRationale)
        val status = audioSessionManager.permissionStatus.value
        _telemetry.update { it.copy(permissionStatus = status) }
        if (granted && _telemetry.value.lastError is VoiceError.PermissionDenied) {
            _telemetry.update { it.copy(lastError = null) }
            if (_coreState.value == CoreState.ERROR) {
                transitionState(VoiceSessionState.IDLE, CoreState.IDLE)
            }
        }
    }

    fun refreshAuthTelemetry() {
        val auth = authConfigProvider()
        _telemetry.update {
            it.copy(
                authMode = auth.activeMode,
                authSummary = auth.redactedSummary(),
                permissionStatus = audioSessionManager.refreshPermissionStatus(),
            )
        }
    }

    suspend fun startContinuousSession(): Boolean {
        sessionConfig = sessionConfig.copy(continuousMode = true)
        return startSessionInternal(captureImmediately = true)
    }

    suspend fun startPushToTalkPress(): Boolean {
        sessionConfig = sessionConfig.copy(continuousMode = false)
        if (!sessionRequestedActive.get() || !liveProvider.isConnected) {
            val started = startSessionInternal(captureImmediately = false)
            if (!started) return false
        }

        // If JARVIS is speaking, pressing PTT interrupts playback right away
        if (_telemetry.value.sessionState == VoiceSessionState.SPEAKING || voiceEngine.isPlaybackActive.value) {
            voiceEngine.interruptPlayback()
        }

        val captureRes = voiceEngine.startCapture()
        if (captureRes is AudioInputResult.Failed) {
            handleSessionFailure(captureRes.error)
            return false
        }

        voiceEngine.setMuted(false)
        liveProvider.sendActivityStart()
        _telemetry.update { it.copy(isPushToTalkPressed = true, isMuted = false, lastError = null) }
        transitionState(VoiceSessionState.LISTENING, CoreState.LISTENING)
        return true
    }

    suspend fun releasePushToTalk() {
        if (!_telemetry.value.isPushToTalkPressed) return
        _telemetry.update { it.copy(isPushToTalkPressed = false) }
        voiceEngine.stopCaptureOnly()
        if (liveProvider.isConnected) {
            liveProvider.sendActivityEnd()
            transitionState(VoiceSessionState.THINKING, CoreState.THINKING)
        }
    }

    suspend fun setMuted(muted: Boolean) {
        voiceEngine.setMuted(muted)
        _telemetry.update { it.copy(isMuted = muted) }
        if (sessionRequestedActive.get()) {
            if (muted) {
                transitionState(VoiceSessionState.MUTED, CoreState.MUTED)
            } else {
                val targetSession = if (voiceEngine.isPlaybackActive.value) VoiceSessionState.SPEAKING else VoiceSessionState.LISTENING
                val targetCore = if (voiceEngine.isPlaybackActive.value) CoreState.SPEAKING else CoreState.LISTENING
                transitionState(targetSession, targetCore)
            }
        } else {
            transitionState(
                sessionState = if (muted) VoiceSessionState.MUTED else VoiceSessionState.IDLE,
                coreState = if (muted) CoreState.MUTED else CoreState.IDLE,
            )
        }
    }

    suspend fun interruptAssistantSpeech() {
        if (!sessionRequestedActive.get()) return
        voiceEngine.interruptPlayback()
        val nextSession = if (_telemetry.value.isMuted) VoiceSessionState.MUTED else VoiceSessionState.LISTENING
        val nextCore = if (_telemetry.value.isMuted) CoreState.MUTED else CoreState.LISTENING
        transitionState(nextSession, nextCore)
    }

    suspend fun stopSession(clearResumption: Boolean = true) {
        sessionRequestedActive.set(false)
        reconnectJob?.cancel()
        reconnectJob = null
        outboundPumpJob?.cancel()
        outboundPumpJob = null
        providerEventsJob?.cancel()
        providerEventsJob = null

        voiceEngine.stopAll()
        liveProvider.disconnect(clearResumptionHandle = clearResumption)

        _telemetry.update {
            it.copy(
                isSessionActive = false,
                isPushToTalkPressed = false,
                speechDetected = false,
                playbackActive = false,
                reconnectAttempt = 0,
                interimInputTranscript = "",
                sessionState = if (it.isMuted) VoiceSessionState.MUTED else VoiceSessionState.IDLE,
            )
        }
        _coreState.value = if (_telemetry.value.isMuted) CoreState.MUTED else CoreState.IDLE
    }

    suspend fun onBackgrounded() {
        if (sessionRequestedActive.get() || voiceEngine.isCaptureActive.value) {
            stopSession(clearResumption = false)
            _transcriptEvents.tryEmit(
                VoiceTranscriptEvent.SystemNotice("Live microphone stopped automatically when app left foreground."),
            )
        }
    }

    fun dispose() {
        scope.launch {
            stopSession(clearResumption = true)
            stateSyncJob?.cancel()
        }
    }

    private suspend fun startSessionInternal(captureImmediately: Boolean): Boolean {
        refreshAuthTelemetry()
        val perm = audioSessionManager.refreshPermissionStatus()
        if (perm != VoicePermissionStatus.GRANTED) {
            _telemetry.update {
                it.copy(
                    permissionStatus = perm,
                    sessionState = VoiceSessionState.REQUESTING_PERMISSION,
                    lastError = VoiceError.PermissionDenied,
                )
            }
            _coreState.value = CoreState.ERROR
            return false
        }

        val auth = authConfigProvider()
        if (!auth.isConfigured()) {
            handleSessionFailure(VoiceError.Unconfigured())
            return false
        }

        reconnectJob?.cancel()
        sessionRequestedActive.set(true)
        _telemetry.update {
            it.copy(
                isSessionActive = true,
                lastError = null,
                reconnectAttempt = 0,
                interimInputTranscript = "",
            )
        }
        transitionState(VoiceSessionState.CONNECTING, CoreState.THINKING)

        val outRes = voiceEngine.prepareAudioOutput()
        if (outRes is AudioOutputResult.Failed) {
            handleSessionFailure(outRes.error)
            return false
        }

        if (captureImmediately) {
            val inRes = voiceEngine.startCapture()
            if (inRes is AudioInputResult.Failed) {
                voiceEngine.stopAll()
                handleSessionFailure(inRes.error)
                return false
            }
        }

        startProviderEventCollector()
        val connectRes = liveProvider.connect(
            sessionConfig = sessionConfig,
            tools = tools,
            useSavedResumptionHandle = true,
        )
        if (connectRes.isFailure) {
            val err = (connectRes.exceptionOrNull() as? VoiceTransportException)?.error
                ?: VoiceError.NetworkDisconnected("Unable to connect Gemini Live.")
            voiceEngine.stopAll()
            handleSessionFailure(err)
            return false
        }

        startOutboundAudioPump()
        if (captureImmediately) {
            val muted = _telemetry.value.isMuted
            transitionState(
                sessionState = if (muted) VoiceSessionState.MUTED else VoiceSessionState.LISTENING,
                coreState = if (muted) CoreState.MUTED else CoreState.LISTENING,
            )
        } else {
            transitionState(VoiceSessionState.IDLE, CoreState.IDLE)
        }
        return true
    }

    private fun startOutboundAudioPump() {
        outboundPumpJob?.cancel()
        outboundPumpJob = scope.launch {
            voiceEngine.outboundAudioChunks.collect { pcm16k ->
                if (!sessionRequestedActive.get() || _telemetry.value.isMuted) return@collect
                if (liveProvider.isConnected) {
                    liveProvider.sendPcm16kMono(pcm16k)
                }
            }
        }
    }

    private fun startProviderEventCollector() {
        providerEventsJob?.cancel()
        providerEventsJob = scope.launch {
            liveProvider.events.collect { event ->
                if (!sessionRequestedActive.get()) return@collect
                when (event) {
                    LiveProviderEvent.Ready -> {
                        _telemetry.update { it.copy(reconnectAttempt = 0, lastError = null) }
                    }

                    is LiveProviderEvent.InputTranscript -> {
                        if (event.isInterim) {
                            _telemetry.update { it.copy(interimInputTranscript = event.text) }
                        } else {
                            _telemetry.update { it.copy(interimInputTranscript = "") }
                            _transcriptEvents.tryEmit(VoiceTranscriptEvent.UserSpeech(event.text, isInterim = false))
                        }
                    }

                    is LiveProviderEvent.AudioOutput -> {
                        if (_coreState.value == CoreState.CONFIRMATION) return@collect
                        if (_telemetry.value.sessionState != VoiceSessionState.SPEAKING) {
                            transitionState(VoiceSessionState.SPEAKING, CoreState.SPEAKING)
                        }
                        voiceEngine.playAssistantAudio(event.pcm16LeBytes, event.sampleRateHz)
                    }

                    is LiveProviderEvent.OutputTranscript -> {
                        _transcriptEvents.tryEmit(VoiceTranscriptEvent.AssistantSpeech(event.text))
                    }

                    is LiveProviderEvent.ModelText -> {
                        _transcriptEvents.tryEmit(VoiceTranscriptEvent.AssistantSpeech(event.text))
                    }

                    LiveProviderEvent.Interrupted -> {
                        voiceEngine.interruptPlayback()
                        val muted = _telemetry.value.isMuted
                        transitionState(
                            sessionState = if (muted) VoiceSessionState.MUTED else VoiceSessionState.LISTENING,
                            coreState = if (muted) CoreState.MUTED else CoreState.LISTENING,
                        )
                    }

                    is LiveProviderEvent.InteractionStatusChanged -> {
                        if (event.status.equals("IN_PROGRESS", ignoreCase = true) &&
                            _telemetry.value.sessionState != VoiceSessionState.SPEAKING
                        ) {
                            transitionState(VoiceSessionState.THINKING, CoreState.THINKING)
                        }
                    }

                    LiveProviderEvent.TurnComplete -> {
                        voiceEngine.markAssistantTurnAudioComplete()
                        _telemetry.update { it.copy(interimInputTranscript = "") }
                        val nextSession = when {
                            _telemetry.value.isMuted -> VoiceSessionState.MUTED
                            sessionConfig.continuousMode -> VoiceSessionState.LISTENING
                            else -> VoiceSessionState.IDLE
                        }
                        val nextCore = when {
                            _telemetry.value.isMuted -> CoreState.MUTED
                            sessionConfig.continuousMode -> CoreState.LISTENING
                            else -> CoreState.IDLE
                        }
                        transitionState(nextSession, nextCore)
                    }

                    is LiveProviderEvent.ToolCallRequested -> {
                        transitionState(VoiceSessionState.THINKING, CoreState.EXECUTING)
                        for (call in event.calls) {
                            val result = runCatching { toolDispatcher.dispatch(call) }
                                .getOrElse { JSONObject().put("error", it.message ?: "Tool error") }
                            liveProvider.sendToolResponse(call.id, call.name, result)
                        }
                    }

                    is LiveProviderEvent.GoAway -> {
                        _transcriptEvents.tryEmit(
                            VoiceTranscriptEvent.SystemNotice("Live session rotating gracefully (${event.timeLeft ?: "goAway"})..."),
                        )
                        scheduleReconnect(reasonError = VoiceError.SessionExpired())
                    }

                    is LiveProviderEvent.Disconnected -> {
                        if (!event.wasClean && sessionRequestedActive.get()) {
                            val err = event.error ?: VoiceError.NetworkDisconnected()
                            if (err is VoiceError.SessionExpired || err is VoiceError.NetworkDisconnected) {
                                scheduleReconnect(reasonError = err)
                            } else {
                                voiceEngine.stopAll()
                                handleSessionFailure(err)
                            }
                        }
                    }
                }
            }
        }
    }

    private fun scheduleReconnect(reasonError: VoiceError) {
        if (!sessionRequestedActive.get()) return
        if (reconnectJob?.isActive == true) return

        reconnectJob = scope.launch {
            if (reasonError is VoiceError.SessionExpired) {
                liveProvider.invalidateToken()
            }
            liveProvider.disconnect(clearResumptionHandle = false)

            for (attempt in 1..maxReconnectAttempts) {
                if (!sessionRequestedActive.get()) return@launch
                _telemetry.update {
                    it.copy(
                        reconnectAttempt = attempt,
                        sessionState = VoiceSessionState.RECONNECTING,
                        lastError = reasonError,
                    )
                }
                _coreState.value = CoreState.THINKING

                delay(reconnectBaseDelayMs * (1L shl (attempt - 1)))
                if (!sessionRequestedActive.get()) return@launch

                val res = liveProvider.connect(
                    sessionConfig = sessionConfig,
                    tools = tools,
                    useSavedResumptionHandle = true,
                )
                if (res.isSuccess) {
                    _telemetry.update { it.copy(reconnectAttempt = 0, lastError = null) }
                    val muted = _telemetry.value.isMuted
                    val nextSession = when {
                        muted -> VoiceSessionState.MUTED
                        sessionConfig.continuousMode -> VoiceSessionState.LISTENING
                        else -> VoiceSessionState.IDLE
                    }
                    val nextCore = when {
                        muted -> CoreState.MUTED
                        sessionConfig.continuousMode -> CoreState.LISTENING
                        else -> CoreState.IDLE
                    }
                    transitionState(nextSession, nextCore)
                    _transcriptEvents.tryEmit(
                        VoiceTranscriptEvent.SystemNotice("Gemini Live voice reconnected cleanly."),
                    )
                    return@launch
                }
            }

            voiceEngine.stopAll()
            handleSessionFailure(reasonError)
        }
    }

    private fun handleSessionFailure(error: VoiceError) {
        sessionRequestedActive.set(false)
        outboundPumpJob?.cancel()
        providerEventsJob?.cancel()
        val mappedCore = when (error) {
            is VoiceError.NetworkDisconnected -> CoreState.OFFLINE
            else -> CoreState.ERROR
        }
        _telemetry.update {
            it.copy(
                isSessionActive = false,
                isPushToTalkPressed = false,
                speechDetected = false,
                playbackActive = false,
                sessionState = if (error is VoiceError.PermissionDenied) VoiceSessionState.REQUESTING_PERMISSION else VoiceSessionState.ERROR,
                lastError = error,
            )
        }
        _coreState.value = mappedCore
        _transcriptEvents.tryEmit(
            VoiceTranscriptEvent.SystemNotice(error.sanitizedMessage(), isError = true),
        )
    }

    private fun transitionState(sessionState: VoiceSessionState, coreState: CoreState) {
        _telemetry.update { it.copy(sessionState = sessionState) }
        _coreState.value = coreState
    }
}
