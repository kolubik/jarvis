package com.jarvis.core.state

import com.jarvis.core.ai.AiGateway
import com.jarvis.core.ai.AiGatewayError
import com.jarvis.core.ai.AiGatewayException
import com.jarvis.core.ai.AiStreamEvent
import com.jarvis.core.ai.AiTransportConfig
import com.jarvis.core.ai.ConversationContextManager
import com.jarvis.core.ai.ModelManager
import com.jarvis.core.ai.ModelManagerState
import com.jarvis.core.ai.ProviderConnectionStatus
import com.jarvis.core.ai.ThinkingLevelOption
import com.jarvis.core.domain.ActivityEvent
import com.jarvis.core.domain.ActivityKind
import com.jarvis.core.domain.AndroidToolCapability
import com.jarvis.core.domain.AssistantMessage
import com.jarvis.core.domain.AudioEnvelope
import com.jarvis.core.domain.AutomationRule
import com.jarvis.core.domain.ConfirmationPrompt
import com.jarvis.core.domain.ConnectionStatus
import com.jarvis.core.domain.ContentLoadState
import com.jarvis.core.domain.CoreState
import com.jarvis.core.domain.JarvisDestination
import com.jarvis.core.domain.JarvisSettings
import com.jarvis.core.domain.MemoryCategory
import com.jarvis.core.domain.MemoryEntry
import com.jarvis.core.domain.MessageSender
import com.jarvis.core.domain.QualityTier
import com.jarvis.core.domain.RiskTier
import com.jarvis.core.domain.SimulatedAudioEngine
import com.jarvis.core.domain.SystemTelemetrySnapshot
import com.jarvis.core.domain.ToolCategory
import com.jarvis.core.domain.VoiceInputMode
import com.jarvis.core.voice.LiveThinkingLevel
import com.jarvis.core.voice.VoicePermissionStatus
import com.jarvis.core.voice.VoiceSessionOrchestrator
import com.jarvis.core.voice.VoiceSessionState
import com.jarvis.core.voice.VoiceTranscriptEvent
import com.jarvis.core.voice.VoiceUiTelemetry
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.util.concurrent.atomic.AtomicInteger

class JarvisStateController(
    private val scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Default),
    enableAudioLoop: Boolean = true,
    private val modelManager: ModelManager = ModelManager(AiTransportConfig()),
    private val contextManager: ConversationContextManager = ConversationContextManager(),
    private val aiGateway: AiGateway? = null,
    private val voiceOrchestrator: VoiceSessionOrchestrator? = null,
) {
    private val idCounter = AtomicInteger(100)
    private val generationSeq = AtomicInteger(0)
    private var turnJob: Job? = null
    private var cycleJob: Job? = null
    private var audioJob: Job? = null
    private var modelObserverJob: Job? = null
    private var voiceObserverJob: Job? = null
    private var pendingToolForConfirmation: AndroidToolCapability? = null
    private var activeVoiceUserMsgId: String? = null
    private var activeVoiceAssistantMsgId: String? = null

    private val _uiState = MutableStateFlow(createInitialState())
    val uiState: StateFlow<JarvisAppUiState> = _uiState.asStateFlow()

    init {
        modelObserverJob = scope.launch {
            modelManager.state.collect { managerState ->
                _uiState.update { current ->
                    current.copy(
                        modelManagerState = managerState,
                        telemetry = refreshTelemetry(
                            base = current.telemetry,
                            state = current.coreState,
                            settings = current.settings,
                            memoryCount = current.memoryEntries.size,
                            modelState = managerState,
                            voiceState = current.voiceTelemetry,
                        ),
                    )
                }
            }
        }
        if (voiceOrchestrator != null) {
            observeVoiceOrchestrator(voiceOrchestrator)
        }
        if (enableAudioLoop) {
            startAudioEnvelopeLoop()
        }
    }

    private fun observeVoiceOrchestrator(orchestrator: VoiceSessionOrchestrator) {
        voiceObserverJob = scope.launch {
            launch {
                orchestrator.telemetry.collect { vTelemetry ->
                    val shouldFinalizeAssistant = vTelemetry.sessionState != VoiceSessionState.SPEAKING &&
                        activeVoiceAssistantMsgId != null
                    if (shouldFinalizeAssistant) {
                        val finishId = activeVoiceAssistantMsgId
                        activeVoiceAssistantMsgId = null
                        if (finishId != null) {
                            updateMessageById(finishId) { it.copy(isStreaming = false) }
                        }
                    }
                    _uiState.update { current ->
                        current.copy(
                            voiceTelemetry = vTelemetry,
                            aiErrorMessage = vTelemetry.lastError?.sanitizedMessage() ?: current.aiErrorMessage,
                            telemetry = refreshTelemetry(
                                base = current.telemetry,
                                state = current.coreState,
                                settings = current.settings,
                                memoryCount = current.memoryEntries.size,
                                modelState = current.modelManagerState,
                                voiceState = vTelemetry,
                            ),
                        )
                    }
                }
            }

            launch {
                orchestrator.coreState.collect { voiceCoreState ->
                    _uiState.update { current ->
                        val activeGate = current.activeConfirmation != null
                        val activeTextStream = current.isAiGenerating
                        val nextCore = if (activeGate || activeTextStream) {
                            current.coreState
                        } else {
                            voiceCoreState
                        }
                        current.copy(
                            coreState = nextCore,
                            telemetry = refreshTelemetry(
                                base = current.telemetry,
                                state = nextCore,
                                settings = current.settings,
                                memoryCount = current.memoryEntries.size,
                                modelState = current.modelManagerState,
                                voiceState = current.voiceTelemetry,
                            ),
                        )
                    }
                }
            }

            launch {
                orchestrator.audioEnvelope.collect { envelope ->
                    if (_uiState.value.voiceTelemetry.isSessionActive) {
                        _uiState.update { it.copy(audioEnvelope = envelope) }
                    }
                }
            }

            launch {
                orchestrator.transcriptEvents.collect { evt ->
                    when (evt) {
                        is VoiceTranscriptEvent.UserSpeech -> {
                            activeVoiceAssistantMsgId?.let { assistantId ->
                                updateMessageById(assistantId) { it.copy(isStreaming = false) }
                                activeVoiceAssistantMsgId = null
                            }
                            val existingId = activeVoiceUserMsgId
                            if (existingId == null) {
                                val newId = "msg-${idCounter.incrementAndGet()}"
                                activeVoiceUserMsgId = newId
                                _uiState.update { current ->
                                    current.copy(
                                        messages = current.messages + AssistantMessage(
                                            id = newId,
                                            sender = MessageSender.USER,
                                            content = evt.text.trimStart(),
                                            timestampLabel = "Live",
                                            toolTag = "LIVE_MIC",
                                        ),
                                    )
                                }
                            } else {
                                updateMessageById(existingId) { msg ->
                                    msg.copy(content = msg.content + evt.text)
                                }
                            }
                        }

                        is VoiceTranscriptEvent.AssistantSpeech -> {
                            activeVoiceUserMsgId = null
                            val existingId = activeVoiceAssistantMsgId
                            if (existingId == null) {
                                val newId = "msg-${idCounter.incrementAndGet()}"
                                activeVoiceAssistantMsgId = newId
                                _uiState.update { current ->
                                    current.copy(
                                        messages = current.messages + AssistantMessage(
                                            id = newId,
                                            sender = MessageSender.JARVIS,
                                            content = evt.text.trimStart(),
                                            timestampLabel = "Live",
                                            toolTag = "GEMINI_LIVE",
                                            isStreaming = true,
                                            modelId = current.voiceTelemetry.modelId,
                                        ),
                                    )
                                }
                            } else {
                                updateMessageById(existingId) { msg ->
                                    msg.copy(content = msg.content + evt.text, isStreaming = true)
                                }
                            }
                        }

                        is VoiceTranscriptEvent.SystemNotice -> {
                            if (evt.isError) {
                                _uiState.update { it.copy(aiErrorMessage = evt.message) }
                            }
                            appendActivity(
                                title = if (evt.isError) "Live Voice Fault" else "Live Voice Notice",
                                summary = evt.message,
                                kind = ActivityKind.VOICE,
                                payload = """{"voiceNotice":true,"isError":${evt.isError}}""",
                            )
                        }
                    }
                }
            }
        }
    }

    private fun startAudioEnvelopeLoop() {
        audioJob = scope.launch {
            var elapsed = 0.0
            while (isActive) {
                val snapshot = _uiState.value
                if (!snapshot.voiceTelemetry.isSessionActive) {
                    val envelope = SimulatedAudioEngine.sampleEnvelope(
                        state = snapshot.coreState,
                        elapsedSeconds = elapsed,
                        reactivityScale = snapshot.settings.audioReactivity,
                    )
                    if (envelope != snapshot.audioEnvelope) {
                        _uiState.update { it.copy(audioEnvelope = envelope) }
                    }
                }
                delay(33L)
                elapsed += 0.033
            }
        }
    }

    fun selectDestination(destination: JarvisDestination) {
        _uiState.update { it.copy(currentDestination = destination) }
    }

    fun setQuickPromptSheetOpen(open: Boolean) {
        _uiState.update { it.copy(quickPromptSheetOpen = open) }
    }

    fun setCoreState(state: CoreState, logEvent: Boolean = true) {
        cycleJob?.cancel()
        _uiState.update { current ->
            current.copy(
                coreState = state,
                simulationCycleRunning = false,
                telemetry = refreshTelemetry(
                    base = current.telemetry,
                    state = state,
                    settings = current.settings,
                    memoryCount = current.memoryEntries.size,
                ),
            )
        }
        if (logEvent) {
            appendActivity(
                title = "Core state → ${state.displayLabel}",
                summary = state.statusSubtitle,
                kind = ActivityKind.SYSTEM,
                payload = """{"coreState":"${state.name}","mode":"SIMULATED"}""",
            )
        }
    }

    fun toggleMute() {
        val current = _uiState.value.coreState
        val next = if (current == CoreState.MUTED) CoreState.IDLE else CoreState.MUTED
        if (voiceOrchestrator != null && _uiState.value.voiceTelemetry.isSessionActive) {
            scope.launch { voiceOrchestrator.setMuted(next == CoreState.MUTED) }
            return
        }
        turnJob?.cancel()
        setCoreState(next)
        if (voiceOrchestrator != null) {
            scope.launch { voiceOrchestrator.setMuted(next == CoreState.MUTED) }
        }
    }

    fun startOrToggleLiveVoiceSession() {
        val orchestrator = voiceOrchestrator
        if (orchestrator == null) {
            triggerSimulatedVoiceInteraction()
            return
        }
        if (_uiState.value.voiceTelemetry.isSessionActive) {
            stopLiveVoiceSession()
            return
        }
        if (_uiState.value.coreState == CoreState.OFFLINE) {
            _uiState.update {
                it.copy(aiErrorMessage = "Device is in Offline mode. Restore Online in Settings to start Gemini Live.")
            }
            return
        }
        orchestrator.refreshAuthTelemetry()
        val perm = _uiState.value.voiceTelemetry.permissionStatus
        if (perm != VoicePermissionStatus.GRANTED) {
            _uiState.update { it.copy(voicePermissionRationaleVisible = true) }
            return
        }
        cycleJob?.cancel()
        turnJob?.cancel()
        scope.launch {
            orchestrator.startContinuousSession()
        }
    }

    fun startPushToTalk() {
        val orchestrator = voiceOrchestrator ?: return
        orchestrator.refreshAuthTelemetry()
        if (_uiState.value.voiceTelemetry.permissionStatus != VoicePermissionStatus.GRANTED) {
            _uiState.update { it.copy(voicePermissionRationaleVisible = true) }
            return
        }
        cycleJob?.cancel()
        turnJob?.cancel()
        scope.launch {
            orchestrator.startPushToTalkPress()
        }
    }

    fun releasePushToTalk() {
        val orchestrator = voiceOrchestrator ?: return
        scope.launch {
            orchestrator.releasePushToTalk()
        }
    }

    fun stopLiveVoiceSession() {
        val orchestrator = voiceOrchestrator ?: return
        activeVoiceUserMsgId = null
        activeVoiceAssistantMsgId?.let { id ->
            updateMessageById(id) { it.copy(isStreaming = false) }
            activeVoiceAssistantMsgId = null
        }
        scope.launch {
            orchestrator.stopSession()
        }
    }

    fun interruptVoicePlayback() {
        val orchestrator = voiceOrchestrator ?: return
        scope.launch {
            orchestrator.interruptAssistantSpeech()
        }
    }

    fun onMicrophonePermissionResult(
        granted: Boolean,
        shouldShowRationale: Boolean,
        autoStartOnGrant: Boolean = true,
    ) {
        val orchestrator = voiceOrchestrator ?: return
        orchestrator.updatePermissionResult(granted, shouldShowRationale)
        _uiState.update { it.copy(voicePermissionRationaleVisible = !granted) }
        if (granted && autoStartOnGrant && _uiState.value.settings.voiceMode == VoiceInputMode.CONTINUOUS) {
            scope.launch {
                orchestrator.startContinuousSession()
            }
        }
    }

    fun dismissVoicePermissionRationale() {
        _uiState.update { it.copy(voicePermissionRationaleVisible = false) }
    }

    fun selectLiveVoiceName(voiceName: String) {
        voiceOrchestrator?.updateConfig { it.copy(voiceName = voiceName) }
    }

    fun selectLiveThinkingLevel(level: LiveThinkingLevel) {
        voiceOrchestrator?.updateConfig { it.copy(thinkingLevel = level) }
    }

    fun onAppBackgrounded() {
        val orchestrator = voiceOrchestrator ?: return
        scope.launch {
            orchestrator.onBackgrounded()
        }
    }

    fun toggleStateDemoCycle() {
        if (_uiState.value.simulationCycleRunning) {
            cycleJob?.cancel()
            _uiState.update { it.copy(simulationCycleRunning = false) }
            setCoreState(CoreState.IDLE, logEvent = false)
            return
        }

        cycleJob?.cancel()
        turnJob?.cancel()
        _uiState.update { it.copy(simulationCycleRunning = true) }
        cycleJob = scope.launch {
            val sequence = listOf(
                CoreState.LISTENING,
                CoreState.THINKING,
                CoreState.SPEAKING,
                CoreState.EXECUTING,
                CoreState.CONFIRMATION,
                CoreState.MUTED,
                CoreState.OFFLINE,
                CoreState.ERROR,
                CoreState.IDLE,
            )
            for (stepState in sequence) {
                if (!isActive) break
                _uiState.update { current ->
                    current.copy(
                        coreState = stepState,
                        telemetry = refreshTelemetry(
                            base = current.telemetry,
                            state = stepState,
                            settings = current.settings,
                            memoryCount = current.memoryEntries.size,
                        ),
                    )
                }
                delay(1_800L)
            }
            _uiState.update { it.copy(simulationCycleRunning = false) }
        }
    }

    fun triggerSimulatedVoiceInteraction() {
        if (voiceOrchestrator != null) {
            startOrToggleLiveVoiceSession()
            return
        }
        if (_uiState.value.coreState == CoreState.MUTED) {
            setCoreState(CoreState.IDLE)
            return
        }
        if (_uiState.value.coreState == CoreState.OFFLINE) {
            appendAssistantMessage(
                sender = MessageSender.JARVIS,
                content = "Network link is currently simulated offline. Restore Online in Settings to resume.",
            )
            return
        }
        runSimulatedTurn("Run diagnostics on power thermal envelope and active telemetry.")
    }

    fun submitPrompt(rawPrompt: String) {
        val text = rawPrompt.trim()
        if (text.isEmpty()) {
            _uiState.update { it.copy(aiErrorMessage = AiGatewayError.EmptyPrompt.userMessage) }
            return
        }

        if (aiGateway == null) {
            runSimulatedTurn(text)
            return
        }

        cycleJob?.cancel()
        turnJob?.cancel()

        val activeModel = _uiState.value.modelManagerState.selectedModel
        if (_uiState.value.coreState == CoreState.OFFLINE) {
            val sanitizedPrompt = ConversationContextManager.sanitizeSecrets(text)
            appendAssistantMessage(sender = MessageSender.USER, content = sanitizedPrompt)
            val errMsg = "Core is currently offline. Restore Online in Settings before sending Gemini requests."
            appendAssistantMessage(
                sender = MessageSender.JARVIS,
                content = errMsg,
                toolTag = "OFFLINE",
                isError = true,
                modelId = activeModel.id,
            )
            _uiState.update {
                it.copy(
                    aiErrorMessage = errMsg,
                    lastFailedPrompt = text,
                )
            }
            return
        }

        val myGenId = generationSeq.incrementAndGet()
        val sanitizedDisplayPrompt = ConversationContextManager.sanitizeSecrets(text)
        appendAssistantMessage(sender = MessageSender.USER, content = sanitizedDisplayPrompt)

        val assistantMsgId = "msg-${idCounter.incrementAndGet()}"
        val placeholder = AssistantMessage(
            id = assistantMsgId,
            sender = MessageSender.JARVIS,
            content = "",
            timestampLabel = "Now",
            toolTag = activeModel.id,
            isStreaming = true,
            modelId = activeModel.id,
        )

        _uiState.update { current ->
            current.copy(
                messages = current.messages + placeholder,
                isAiGenerating = true,
                aiErrorMessage = null,
                lastFailedPrompt = null,
                simulationCycleRunning = false,
                coreState = CoreState.THINKING,
                telemetry = refreshTelemetry(
                    base = current.telemetry,
                    state = CoreState.THINKING,
                    settings = current.settings,
                    memoryCount = current.memoryEntries.size,
                    modelState = current.modelManagerState,
                ),
            )
        }

        appendActivity(
            title = "Prompt sent to ${activeModel.displayName}",
            summary = sanitizedDisplayPrompt.take(80),
            kind = ActivityKind.VOICE,
            payload = """{"model":"${activeModel.id}","streaming":${_uiState.value.modelManagerState.generationConfig.streamingEnabled}}""",
        )

        val streamBuffer = StringBuilder()
        var totalTokensUsed: Int? = null

        turnJob = scope.launch {
            try {
                aiGateway.streamTurn(text).collect { event ->
                    if (generationSeq.get() != myGenId) return@collect
                    when (event) {
                        is AiStreamEvent.Delta -> {
                            streamBuffer.append(event.textChunk)
                            updateMessageById(assistantMsgId) { msg ->
                                msg.copy(
                                    content = streamBuffer.toString(),
                                    isStreaming = true,
                                    isError = false,
                                )
                            }
                            if (_uiState.value.coreState == CoreState.THINKING) {
                                updateStateOnly(CoreState.SPEAKING)
                            }
                        }
                        is AiStreamEvent.Completed -> {
                            val resolved = event.fullText.ifBlank { streamBuffer.toString() }
                            totalTokensUsed = event.usage?.totalTokens
                            updateMessageById(assistantMsgId) { msg ->
                                msg.copy(
                                    content = resolved,
                                    isStreaming = false,
                                    isError = false,
                                    totalTokens = totalTokensUsed,
                                    modelId = activeModel.id,
                                )
                            }
                        }
                    }
                }

                if (generationSeq.get() == myGenId) {
                    updateMessageById(assistantMsgId) { msg ->
                        msg.copy(
                            content = msg.content.ifBlank { streamBuffer.toString() },
                            isStreaming = false,
                        )
                    }
                    _uiState.update { current ->
                        current.copy(
                            isAiGenerating = false,
                            coreState = CoreState.IDLE,
                            telemetry = refreshTelemetry(
                                base = current.telemetry,
                                state = CoreState.IDLE,
                                settings = current.settings,
                                memoryCount = current.memoryEntries.size,
                                modelState = current.modelManagerState,
                            ),
                        )
                    }
                    appendActivity(
                        title = "Gemini turn completed",
                        summary = "${activeModel.displayName} • ${totalTokensUsed?.let { "$it tokens" } ?: "completed"}",
                        kind = ActivityKind.SYSTEM,
                        payload = """{"model":"${activeModel.id}","totalTokens":${totalTokensUsed ?: 0}}""",
                    )
                }
            } catch (ce: CancellationException) {
                if (generationSeq.get() == myGenId) {
                    val partial = streamBuffer.toString().trimEnd()
                    val cancelledText = if (partial.isNotEmpty()) {
                        "$partial\n\n[Generation cancelled]"
                    } else {
                        "Generation cancelled."
                    }
                    updateMessageById(assistantMsgId) { msg ->
                        msg.copy(
                            content = cancelledText,
                            isStreaming = false,
                            isError = false,
                            toolTag = "CANCELLED",
                        )
                    }
                    _uiState.update { current ->
                        current.copy(
                            isAiGenerating = false,
                            coreState = CoreState.IDLE,
                            telemetry = refreshTelemetry(
                                base = current.telemetry,
                                state = CoreState.IDLE,
                                settings = current.settings,
                                memoryCount = current.memoryEntries.size,
                                modelState = current.modelManagerState,
                            ),
                        )
                    }
                }
                throw ce
            } catch (t: Throwable) {
                if (generationSeq.get() == myGenId) {
                    val err = (t as? AiGatewayException)?.error
                        ?: AiGatewayError.ProviderFailure(userMessage = t.message ?: "Unexpected AI gateway failure.")
                    val safeMessage = ConversationContextManager.sanitizeSecrets(err.userMessage)
                    updateMessageById(assistantMsgId) { msg ->
                        msg.copy(
                            content = safeMessage,
                            isStreaming = false,
                            isError = true,
                            toolTag = "AI_ERROR",
                        )
                    }
                    _uiState.update { current ->
                        current.copy(
                            isAiGenerating = false,
                            aiErrorMessage = safeMessage,
                            lastFailedPrompt = text,
                            coreState = CoreState.ERROR,
                            telemetry = refreshTelemetry(
                                base = current.telemetry,
                                state = CoreState.ERROR,
                                settings = current.settings,
                                memoryCount = current.memoryEntries.size,
                                modelState = current.modelManagerState,
                            ),
                        )
                    }
                    appendActivity(
                        title = "AI Gateway Error",
                        summary = safeMessage,
                        kind = ActivityKind.SYSTEM,
                        payload = """{"model":"${activeModel.id}","retryable":${err.retryable}}""",
                    )
                }
            }
        }
    }

    fun cancelAiGeneration() {
        if (!_uiState.value.isAiGenerating) return
        turnJob?.cancel()
        modelManager.recordError(AiGatewayError.Cancelled)
        appendActivity(
            title = "AI generation cancelled",
            summary = "Operator aborted active Gemini stream",
            kind = ActivityKind.SYSTEM,
            payload = """{"action":"CANCEL_AI"}""",
        )
    }

    fun retryLastFailedPrompt() {
        val prompt = _uiState.value.lastFailedPrompt ?: return
        _uiState.update { current ->
            var trimmed = current.messages
            if (trimmed.lastOrNull()?.isError == true) {
                trimmed = trimmed.dropLast(1)
                if (trimmed.lastOrNull()?.sender == MessageSender.USER &&
                    trimmed.lastOrNull()?.content == ConversationContextManager.sanitizeSecrets(prompt)
                ) {
                    trimmed = trimmed.dropLast(1)
                }
            }
            current.copy(
                messages = trimmed,
                aiErrorMessage = null,
                lastFailedPrompt = null,
                coreState = CoreState.IDLE,
            )
        }
        submitPrompt(prompt)
    }

    fun dismissAiError() {
        _uiState.update { current ->
            val nextCore = if (current.coreState == CoreState.ERROR) CoreState.IDLE else current.coreState
            current.copy(
                aiErrorMessage = null,
                coreState = nextCore,
            )
        }
    }

    fun clearConversation() {
        generationSeq.incrementAndGet()
        turnJob?.cancel()
        contextManager.clear()
        _uiState.update { current ->
            current.copy(
                messages = emptyList(),
                isAiGenerating = false,
                aiErrorMessage = null,
                lastFailedPrompt = null,
                coreState = if (current.coreState == CoreState.ERROR || current.coreState == CoreState.SPEAKING || current.coreState == CoreState.THINKING) {
                    CoreState.IDLE
                } else {
                    current.coreState
                },
            )
        }
        appendActivity(
            title = "Conversation cleared",
            summary = "Reset active Assistant messages and bounded context window",
            kind = ActivityKind.SYSTEM,
            payload = """{"action":"CLEAR_CONTEXT"}""",
        )
    }

    fun selectAiModel(modelId: String) {
        modelManager.selectModel(modelId)
        appendActivity(
            title = "AI model → $modelId",
            summary = "Updated active Gemini model tier",
            kind = ActivityKind.SYSTEM,
            payload = """{"modelId":"$modelId"}""",
        )
    }

    fun setAiThinkingLevel(level: ThinkingLevelOption) {
        modelManager.setThinkingLevel(level)
    }

    fun setAiStreamingEnabled(enabled: Boolean) {
        modelManager.setStreamingEnabled(enabled)
    }

    fun setAiTimeoutSeconds(seconds: Int) {
        modelManager.setTimeoutMs(seconds * 1_000L)
    }

    fun setContextMaxTurns(turns: Int) {
        contextManager.updateLimits(maxTurns = turns)
        _uiState.update { it.copy(contextMaxTurns = contextManager.currentConfig().maxTurns) }
    }

    private fun runSimulatedTurn(text: String) {
        cycleJob?.cancel()
        turnJob?.cancel()

        appendAssistantMessage(sender = MessageSender.USER, content = text)
        appendActivity(
            title = "Simulated voice/text prompt",
            summary = text,
            kind = ActivityKind.VOICE,
            payload = """{"prompt":"${text.take(64)}","transport":"SIMULATED_LOCAL"}""",
        )

        if (_uiState.value.coreState == CoreState.OFFLINE) {
            appendAssistantMessage(
                sender = MessageSender.JARVIS,
                content = "Offline mode active. Cached local telemetry remains readable; cloud reasoning is deferred.",
            )
            return
        }

        val requiresGate = listOf("hotspot", "wifi", "bluetooth", "call", "sms", "reboot", "confirm")
            .any { text.contains(it, ignoreCase = true) }

        turnJob = scope.launch {
            updateStateOnly(CoreState.LISTENING)
            delay(850L)

            updateStateOnly(CoreState.THINKING)
            delay(1_150L)

            if (requiresGate) {
                val prompt = ConfirmationPrompt(
                    challengeId = "chal-${idCounter.incrementAndGet()}",
                    actionTitle = "Confirm Sensitive System Action",
                    summary = "Request \"$text\" touches device control boundaries (Tier T2). Approve simulated execution?",
                    targetPackageOrEndpoint = "com.android.settings / ConnectivityGate",
                    riskTier = RiskTier.T2,
                    argsDigestPreview = "sha256:sim_${text.hashCode().toUInt().toString(16)}",
                )
                _uiState.update { it.copy(activeConfirmation = prompt) }
                updateStateOnly(CoreState.CONFIRMATION)
                appendAssistantMessage(
                    sender = MessageSender.SYSTEM_TOOL,
                    content = "Tier T2 confirmation challenge issued before execution.",
                    toolTag = "POLICY_GATE",
                    riskTier = RiskTier.T2,
                )
                return@launch
            }

            updateStateOnly(CoreState.EXECUTING)
            delay(750L)

            updateStateOnly(CoreState.SPEAKING)
            val reply = buildSimulatedReply(text)
            appendAssistantMessage(
                sender = MessageSender.JARVIS,
                content = reply,
                toolTag = "TELEMETRY_READ",
                riskTier = RiskTier.T0,
            )
            delay(1_700L)

            updateStateOnly(CoreState.IDLE)
        }
    }

    fun triggerToolSimulation(toolId: String) {
        val tool = _uiState.value.tools.firstOrNull { it.id == toolId } ?: return
        turnJob?.cancel()
        cycleJob?.cancel()

        if (tool.riskTier == RiskTier.T2 || tool.riskTier == RiskTier.T3) {
            pendingToolForConfirmation = tool
            val prompt = ConfirmationPrompt(
                challengeId = "tool-${idCounter.incrementAndGet()}",
                actionTitle = "Authorize ${tool.name}",
                summary = "${tool.description} (${tool.androidApiNote}). Simulated policy gate requires explicit approval.",
                targetPackageOrEndpoint = tool.androidApiNote,
                riskTier = tool.riskTier,
                argsDigestPreview = "tool=${tool.id};tier=${tool.riskTier.code};sim=true",
            )
            _uiState.update { it.copy(activeConfirmation = prompt) }
            setCoreState(CoreState.CONFIRMATION, logEvent = false)
            appendActivity(
                title = "Confirmation required: ${tool.name}",
                summary = "Blocked pending ${tool.riskTier.code} confirmation",
                kind = ActivityKind.SECURITY,
                riskTier = tool.riskTier,
                payload = """{"toolId":"${tool.id}","tier":"${tool.riskTier.code}","status":"PENDING_GATE"}""",
            )
        } else {
            turnJob = scope.launch {
                updateStateOnly(CoreState.EXECUTING)
                appendActivity(
                    title = "Simulated tool: ${tool.name}",
                    summary = "Executed read-only / local safe probe",
                    kind = ActivityKind.TOOL,
                    riskTier = tool.riskTier,
                    payload = """{"toolId":"${tool.id}","tier":"${tool.riskTier.code}","result":"SIMULATED_OK"}""",
                )
                appendAssistantMessage(
                    sender = MessageSender.SYSTEM_TOOL,
                    content = "[${tool.riskTier.code}] ${tool.name} completed in simulated sandbox.",
                    toolTag = tool.id.uppercase(),
                    riskTier = tool.riskTier,
                )
                delay(1_250L)
                updateStateOnly(CoreState.IDLE)
            }
        }
    }

    fun approveConfirmation() {
        val active = _uiState.value.activeConfirmation ?: return
        val pendingTool = pendingToolForConfirmation
        pendingToolForConfirmation = null

        _uiState.update { it.copy(activeConfirmation = null) }
        appendActivity(
            title = "Approved: ${active.actionTitle}",
            summary = "User approved ${active.riskTier.code} simulated challenge ${active.challengeId}",
            kind = ActivityKind.SECURITY,
            riskTier = active.riskTier,
            payload = """{"challengeId":"${active.challengeId}","decision":"APPROVED","simulated":true}""",
        )

        turnJob?.cancel()
        turnJob = scope.launch {
            updateStateOnly(CoreState.EXECUTING)
            delay(1_100L)
            updateStateOnly(CoreState.SPEAKING)
            val label = pendingTool?.name ?: active.actionTitle
            appendAssistantMessage(
                sender = MessageSender.JARVIS,
                content = "$label verified and executed in simulated dry-run mode.",
                toolTag = "CONFIRMED_${active.riskTier.code}",
                riskTier = active.riskTier,
            )
            delay(1_300L)
            updateStateOnly(CoreState.IDLE)
        }
    }

    fun rejectConfirmation() {
        val active = _uiState.value.activeConfirmation ?: return
        pendingToolForConfirmation = null
        _uiState.update { it.copy(activeConfirmation = null) }
        appendActivity(
            title = "Denied: ${active.actionTitle}",
            summary = "User rejected ${active.riskTier.code} action",
            kind = ActivityKind.SECURITY,
            riskTier = active.riskTier,
            payload = """{"challengeId":"${active.challengeId}","decision":"DENIED"}""",
        )
        appendAssistantMessage(
            sender = MessageSender.SYSTEM_TOOL,
            content = "${active.actionTitle} cancelled by operator.",
            toolTag = "POLICY_DENIED",
            riskTier = active.riskTier,
        )
        setCoreState(CoreState.IDLE, logEvent = false)
    }

    fun setMemoryFilter(category: MemoryCategory) {
        _uiState.update { it.copy(memoryCategoryFilter = category) }
    }

    fun setMemorySearchQuery(query: String) {
        _uiState.update { it.copy(memorySearchQuery = query) }
    }

    fun setMemoryLoadState(state: ContentLoadState) {
        _uiState.update { it.copy(memoryLoadState = state) }
    }

    fun addMemoryEntry(title: String, detail: String, category: MemoryCategory) {
        val cleanTitle = title.trim()
        val cleanDetail = detail.trim()
        if (cleanTitle.isEmpty() || cleanDetail.isEmpty()) return

        val resolvedCategory = if (category == MemoryCategory.ALL) MemoryCategory.CONTEXT else category
        val entry = MemoryEntry(
            id = "mem-${idCounter.incrementAndGet()}",
            title = cleanTitle,
            detail = cleanDetail,
            category = resolvedCategory,
            updatedAt = "Just now",
            encryptedLocal = true,
        )
        _uiState.update { current ->
            val updatedList = listOf(entry) + current.memoryEntries
            current.copy(
                memoryEntries = updatedList,
                memoryLoadState = ContentLoadState.READY,
                telemetry = refreshTelemetry(current.telemetry, current.coreState, current.settings, updatedList.size),
            )
        }
        appendActivity(
            title = "Memory stored: $cleanTitle",
            summary = "Category ${resolvedCategory.label} (simulated local vault)",
            kind = ActivityKind.SYSTEM,
            payload = """{"memoryId":"${entry.id}","category":"${resolvedCategory.name}"}""",
        )
    }

    fun deleteMemoryEntry(id: String) {
        _uiState.update { current ->
            val updatedList = current.memoryEntries.filterNot { it.id == id }
            current.copy(
                memoryEntries = updatedList,
                telemetry = refreshTelemetry(current.telemetry, current.coreState, current.settings, updatedList.size),
            )
        }
    }

    fun toggleAutomationRule(ruleId: String) {
        var toggledName = ""
        var newEnabled = false
        _uiState.update { current ->
            val updated = current.automationRules.map { rule ->
                if (rule.id == ruleId) {
                    toggledName = rule.name
                    newEnabled = !rule.enabled
                    rule.copy(enabled = newEnabled)
                } else {
                    rule
                }
            }
            current.copy(automationRules = updated)
        }
        if (toggledName.isNotEmpty()) {
            appendActivity(
                title = "Rule ${if (newEnabled) "enabled" else "paused"}: $toggledName",
                summary = "Automation schedule state updated (simulated)",
                kind = ActivityKind.SYSTEM,
                payload = """{"ruleId":"$ruleId","enabled":$newEnabled}""",
            )
        }
    }

    fun selectAutomationRule(ruleId: String?) {
        _uiState.update { it.copy(selectedAutomationRuleId = ruleId) }
    }

    fun setActivityFilter(kind: ActivityKind?) {
        _uiState.update { it.copy(activityFilter = kind) }
    }

    fun setQualityTier(tier: QualityTier) {
        updateSettings { it.copy(qualityTier = tier) }
    }

    fun setReducedMotion(enabled: Boolean) {
        updateSettings { it.copy(reducedMotion = enabled) }
    }

    fun setSystemReducedMotion(enabled: Boolean) {
        _uiState.update { it.copy(systemReducedMotion = enabled) }
    }

    fun setThermalThrottled(throttled: Boolean) {
        _uiState.update { it.copy(thermalThrottled = throttled) }
    }

    fun setAudioReactivity(value: Float) {
        val clamped = value.coerceIn(0f, 1.5f)
        voiceOrchestrator?.setAudioReactivityScale(clamped)
        updateSettings { it.copy(audioReactivity = clamped) }
    }

    fun setVoiceInputMode(mode: VoiceInputMode) {
        voiceOrchestrator?.updateConfig { it.copy(continuousMode = mode == VoiceInputMode.CONTINUOUS) }
        updateSettings { it.copy(voiceMode = mode) }
    }

    fun setPrivacyMode(enabled: Boolean) {
        updateSettings { it.copy(privacyMode = enabled) }
        appendActivity(
            title = if (enabled) "Privacy mode enabled" else "Privacy mode disabled",
            summary = if (enabled) "Sensitive memory snippets masked in HUD" else "Full memory previews restored",
            kind = ActivityKind.SECURITY,
            payload = """{"privacyMode":$enabled}""",
        )
    }

    fun setHighContrastHud(enabled: Boolean) {
        updateSettings { it.copy(highContrastHud = enabled) }
    }

    fun toggleSimulatedOffline() {
        val next = if (_uiState.value.coreState == CoreState.OFFLINE) CoreState.IDLE else CoreState.OFFLINE
        if (next == CoreState.OFFLINE && _uiState.value.voiceTelemetry.isSessionActive) {
            stopLiveVoiceSession()
        }
        setCoreState(next)
    }

    fun triggerSimulatedError() {
        setCoreState(CoreState.ERROR)
    }

    fun clearSimulatedFault() {
        setCoreState(CoreState.IDLE)
    }

    fun dispose() {
        turnJob?.cancel()
        cycleJob?.cancel()
        audioJob?.cancel()
        modelObserverJob?.cancel()
        voiceObserverJob?.cancel()
        voiceOrchestrator?.dispose()
        scope.cancel()
    }

    private fun updateSettings(transform: (JarvisSettings) -> JarvisSettings) {
        _uiState.update { current ->
            val updated = transform(current.settings)
            current.copy(
                settings = updated,
                telemetry = refreshTelemetry(
                    base = current.telemetry,
                    state = current.coreState,
                    settings = updated,
                    memoryCount = current.memoryEntries.size,
                    modelState = current.modelManagerState,
                ),
            )
        }
    }

    private fun updateStateOnly(state: CoreState) {
        _uiState.update { current ->
            current.copy(
                coreState = state,
                telemetry = refreshTelemetry(
                    base = current.telemetry,
                    state = state,
                    settings = current.settings,
                    memoryCount = current.memoryEntries.size,
                    modelState = current.modelManagerState,
                ),
            )
        }
    }

    private fun updateMessageById(id: String, transform: (AssistantMessage) -> AssistantMessage) {
        _uiState.update { current ->
            val updated = current.messages.map { msg ->
                if (msg.id == id) transform(msg) else msg
            }
            current.copy(messages = updated)
        }
    }

    private fun appendAssistantMessage(
        sender: MessageSender,
        content: String,
        toolTag: String? = null,
        riskTier: RiskTier? = null,
        isStreaming: Boolean = false,
        isError: Boolean = false,
        modelId: String? = null,
    ) {
        val msg = AssistantMessage(
            id = "msg-${idCounter.incrementAndGet()}",
            sender = sender,
            content = content,
            timestampLabel = "Now",
            toolTag = toolTag,
            riskTier = riskTier,
            isStreaming = isStreaming,
            isError = isError,
            modelId = modelId,
        )
        _uiState.update { it.copy(messages = it.messages + msg) }
    }

    private fun appendActivity(
        title: String,
        summary: String,
        kind: ActivityKind,
        riskTier: RiskTier? = null,
        payload: String,
    ) {
        val event = ActivityEvent(
            id = "evt-${idCounter.incrementAndGet()}",
            title = title,
            summary = summary,
            kind = kind,
            timestamp = "Just now",
            riskTier = riskTier,
            payloadPreview = payload,
        )
        _uiState.update { it.copy(activityEvents = listOf(event) + it.activityEvents.take(49)) }
    }

    private fun buildSimulatedReply(prompt: String): String = when {
        prompt.contains("diagnostic", ignoreCase = true) || prompt.contains("telemetry", ignoreCase = true) ->
            "Simulated diagnostics nominal. Thermal headroom green, Filament renderer locked to configured quality tier, and T0–T3 policy guards armed."
        prompt.contains("memory", ignoreCase = true) ->
            "Local memory vault currently holds ${_uiState.value.memoryEntries.size} simulated entries. Privacy shielding is ${if (_uiState.value.settings.privacyMode) "active" else "standby"}."
        else ->
            "Acknowledged in simulated local mode: \"$prompt\". Configure a backend gateway URL or debug credential to route text prompts through Gemini."
    }

    private fun refreshTelemetry(
        base: SystemTelemetrySnapshot,
        state: CoreState,
        settings: JarvisSettings,
        memoryCount: Int,
        modelState: ModelManagerState = modelManager.state.value,
        voiceState: VoiceUiTelemetry = voiceOrchestrator?.telemetry?.value ?: VoiceUiTelemetry(),
    ): SystemTelemetrySnapshot {
        val conn = when {
            state == CoreState.OFFLINE -> ConnectionStatus.OFFLINE
            state == CoreState.ERROR -> ConnectionStatus.DEGRADED
            voiceState.sessionState == VoiceSessionState.RECONNECTING -> ConnectionStatus.RECONNECTING
            voiceState.isSessionActive -> ConnectionStatus.LIVE_VOICE_ACTIVE
            aiGateway == null -> ConnectionStatus.SIMULATED_READY
            else -> when (modelState.connectionStatus) {
                ProviderConnectionStatus.READY -> ConnectionStatus.LIVE_AI_READY
                ProviderConnectionStatus.CONNECTING,
                ProviderConnectionStatus.STREAMING -> ConnectionStatus.STREAMING
                ProviderConnectionStatus.UNCONFIGURED -> ConnectionStatus.UNCONFIGURED
                ProviderConnectionStatus.OFFLINE -> ConnectionStatus.OFFLINE
                ProviderConnectionStatus.ERROR -> ConnectionStatus.DEGRADED
            }
        }
        val voice = when {
            voiceState.isSessionActive -> when (voiceState.sessionState) {
                VoiceSessionState.LISTENING -> "Live Mic (${voiceState.inputRateHz / 1000}kHz)"
                VoiceSessionState.SPEAKING -> "Live Voice (${voiceState.outputRateHz / 1000}kHz)"
                VoiceSessionState.THINKING -> "Live Reasoning"
                VoiceSessionState.CONNECTING -> "Connecting Live"
                VoiceSessionState.RECONNECTING -> "Reconnecting (${voiceState.reconnectAttempt})"
                VoiceSessionState.MUTED -> "Mic Muted (Live)"
                else -> voiceState.sessionState.label
            }
            state == CoreState.MUTED -> "Muted"
            state == CoreState.LISTENING -> "Capturing (Sim)"
            state == CoreState.SPEAKING -> if (aiGateway != null) "Responding" else "Synthesizing (Sim)"
            state == CoreState.OFFLINE -> "Local Offline"
            voiceOrchestrator != null -> settings.voiceMode.label
            else -> settings.voiceMode.label
        }
        val health = when (state) {
            CoreState.ERROR -> "Fault Guarded"
            CoreState.OFFLINE -> "Degraded Link"
            else -> "Nominal"
        }
        return base.copy(
            systemHealth = health,
            aiConnection = conn,
            voiceStatus = voice,
            memoryStatus = if (settings.privacyMode) "Shielded ($memoryCount items)" else "Vault Ready ($memoryCount items)",
            securityStatus = if (state == CoreState.CONFIRMATION) "Gate Hold Active" else "Policy T0–T3 Armed",
            activeQualityTier = settings.qualityTier,
            estimatedFps = settings.qualityTier.targetFps,
        )
    }

    private fun createInitialState(): JarvisAppUiState {
        val initialMemories = listOf(
            MemoryEntry(
                id = "mem-1",
                title = "Operator Preferred Briefing Style",
                detail = "Concise engineering summaries first; surface risk tiers and confirmation digests before side effects.",
                category = MemoryCategory.PREFERENCES,
                updatedAt = "Today · 09:14",
            ),
            MemoryEntry(
                id = "mem-2",
                title = "JARVIS Neural Core Phase 1.1",
                detail = "Obsidian Gyro-Matrix Filament 3D core with 9 operational states and Material 3 HUD foundation.",
                category = MemoryCategory.PROJECTS,
                updatedAt = "Today · 08:42",
            ),
            MemoryEntry(
                id = "mem-3",
                title = "Primary Acoustic Environment",
                detail = "Quiet workspace baseline; continuous simulated VAD preferred unless muted.",
                category = MemoryCategory.PROFILE,
                updatedAt = "Yesterday",
            ),
            MemoryEntry(
                id = "mem-4",
                title = "Recent Telemetry Check",
                detail = "Battery thermal envelope nominal; adaptive quality tier enabled.",
                category = MemoryCategory.CONTEXT,
                updatedAt = "Yesterday",
            ),
        )

        val initialTools = listOf(
            AndroidToolCapability(
                id = "battery_thermal",
                name = "Battery & Thermal Probe",
                description = "Reads device charge level, temperature, and thermal throttling headroom.",
                category = ToolCategory.TELEMETRY,
                riskTier = RiskTier.T0,
                permissionGranted = true,
                androidApiNote = "BatteryManager / PowerManager.currentThermalStatus",
            ),
            AndroidToolCapability(
                id = "calendar_agenda",
                name = "Upcoming Agenda Summary",
                description = "Reads next scheduled briefings in read-only sandbox.",
                category = ToolCategory.SYSTEM_INTENTS,
                riskTier = RiskTier.T0,
                permissionGranted = true,
                androidApiNote = "CalendarContract (Simulated Read)",
            ),
            AndroidToolCapability(
                id = "focus_timer",
                name = "Set Focus Countdown",
                description = "Creates a local non-destructive alarm/timer alert.",
                category = ToolCategory.SYSTEM_INTENTS,
                riskTier = RiskTier.T1,
                permissionGranted = true,
                androidApiNote = "AlarmClock.ACTION_SET_TIMER",
            ),
            AndroidToolCapability(
                id = "media_duck",
                name = "Audio Focus Calibration",
                description = "Requests transient audio focus during voice turn synthesis.",
                category = ToolCategory.SENSORS_MEDIA,
                riskTier = RiskTier.T1,
                permissionGranted = true,
                androidApiNote = "AudioManager.requestAudioFocus",
            ),
            AndroidToolCapability(
                id = "connectivity_panel",
                name = "Toggle Hotspot / Wi-Fi Bridge",
                description = "Alters system connectivity state via confirmation-gated settings intent.",
                category = ToolCategory.SYSTEM_INTENTS,
                riskTier = RiskTier.T2,
                permissionGranted = false,
                androidApiNote = "Settings.Panel.ACTION_INTERNET_CONNECTIVITY",
            ),
            AndroidToolCapability(
                id = "dispatch_message",
                name = "Dispatch Verified Message",
                description = "Sends external communication requiring explicit biometric/user confirmation.",
                category = ToolCategory.COMMUNICATIONS,
                riskTier = RiskTier.T3,
                permissionGranted = false,
                androidApiNote = "BiometricPrompt + Intent Gate (Simulated)",
            ),
        )

        val initialRules = listOf(
            AutomationRule(
                id = "rule-1",
                name = "Morning Engineering Briefing",
                triggerSummary = "Daily 08:00 · Device docked & unlocked",
                actionSummary = "Summarize calendar + system health in Voice mode",
                enabled = true,
                requiresConfirmation = false,
                scheduleLabel = "08:00 Daily",
            ),
            AutomationRule(
                id = "rule-2",
                name = "Thermal Frame-Pacing Guard",
                triggerSummary = "PowerManager thermal status >= MODERATE",
                actionSummary = "Step Neural Core QualityTier down to preserve responsiveness",
                enabled = true,
                requiresConfirmation = false,
                scheduleLabel = "Event Driven",
            ),
            AutomationRule(
                id = "rule-3",
                name = "Commute Connectivity Handoff",
                triggerSummary = "Leaving Home Geofence + Bluetooth Car Audio",
                actionSummary = "Switch to Push-to-Talk & prompt Wi-Fi state review",
                enabled = false,
                requiresConfirmation = true,
                scheduleLabel = "Geofence Trigger",
            ),
        )

        val initialMessages = if (aiGateway != null) {
            emptyList()
        } else {
            listOf(
                AssistantMessage(
                    id = "msg-1",
                    sender = MessageSender.JARVIS,
                    content = "Neural Core online in simulated local mode. Tap Listen, enter a prompt, or inspect any of the 9 core states.",
                    timestampLabel = "09:15",
                    toolTag = "BOOT_OK",
                    riskTier = RiskTier.T0,
                ),
            )
        }

        val initialEvents = listOf(
            ActivityEvent(
                id = "evt-1",
                title = "Obsidian Gyro-Matrix initialized",
                summary = if (aiGateway != null) {
                    "Filament 3D stage mounted • Gemini AI Core attached"
                } else {
                    "Filament 3D stage mounted in simulated visual shell"
                },
                kind = ActivityKind.SYSTEM,
                timestamp = "09:15",
                payloadPreview = """{"renderer":"Filament 1.81.2","aiCore":${aiGateway != null}}""",
            ),
            ActivityEvent(
                id = "evt-2",
                title = "Security policy T0–T3 armed",
                summary = "Confirmation gates active for T2/T3 capabilities",
                kind = ActivityKind.SECURITY,
                timestamp = "09:15",
                riskTier = RiskTier.T2,
                payloadPreview = """{"tiers":["T0","T1","T2","T3"],"realExecution":false}""",
            ),
        )

        val initialModelState = modelManager.state.value
        val initialVoiceState = voiceOrchestrator?.telemetry?.value ?: VoiceUiTelemetry()
        val initialSettings = JarvisSettings()
        return JarvisAppUiState(
            messages = initialMessages,
            modelManagerState = initialModelState,
            contextMaxTurns = contextManager.currentConfig().maxTurns,
            voiceTelemetry = initialVoiceState,
            memoryEntries = initialMemories,
            tools = initialTools,
            automationRules = initialRules,
            activityEvents = initialEvents,
            telemetry = refreshTelemetry(
                base = SystemTelemetrySnapshot(memoryStatus = "Vault Ready (${initialMemories.size} items)"),
                state = CoreState.IDLE,
                settings = initialSettings,
                memoryCount = initialMemories.size,
                modelState = initialModelState,
                voiceState = initialVoiceState,
            ),
        )
    }
}
