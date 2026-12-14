package com.jarvis.core.voice

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeout
import org.json.JSONObject
import java.net.URLEncoder
import java.nio.charset.StandardCharsets

sealed interface LiveProviderEvent {
    data object Ready : LiveProviderEvent
    data class AudioOutput(val pcm16LeBytes: ByteArray, val sampleRateHz: Int) : LiveProviderEvent
    data class InputTranscript(val text: String, val isInterim: Boolean) : LiveProviderEvent
    data class OutputTranscript(val text: String) : LiveProviderEvent
    data class ModelText(val text: String) : LiveProviderEvent
    data object Interrupted : LiveProviderEvent
    data object TurnComplete : LiveProviderEvent
    data class InteractionStatusChanged(val status: String) : LiveProviderEvent
    data class ToolCallRequested(val calls: List<LiveToolCall>) : LiveProviderEvent
    data class GoAway(val timeLeft: String?) : LiveProviderEvent
    data class Disconnected(val error: VoiceError?, val wasClean: Boolean) : LiveProviderEvent
}

/**
 * Gemini Live API session client handling:
 *  - Backend-mediated ephemeral credential retrieval & expiry checks
 *  - BidiGenerateContent / BidiGenerateContentConstrained WebSocket setup handshake
 *  - Streaming 16kHz PCM frames & activity signals
 *  - Parsing 24kHz audio chunks, multilingual UTF-8 transcripts, interruptions, goAway, and resumption handles
 */
class GeminiLiveProvider(
    private val authConfigProvider: () -> LiveAuthConfig,
    private val transport: RealtimeVoiceTransport = OkHttpRealtimeVoiceTransport(),
    private val tokenProvider: EphemeralTokenProvider = HttpEphemeralTokenProvider(),
    private val clockMs: () -> Long = { System.currentTimeMillis() },
    private val scope: CoroutineScope = CoroutineScope(SupervisorJob()),
) {
    private val _events = MutableSharedFlow<LiveProviderEvent>(
        replay = 0,
        extraBufferCapacity = 256,
        onBufferOverflow = BufferOverflow.DROP_OLDEST,
    )
    val events: Flow<LiveProviderEvent> = _events.asSharedFlow()

    private val _resumptionHandle = MutableStateFlow<String?>(null)
    val resumptionHandle: StateFlow<String?> = _resumptionHandle.asStateFlow()

    private val _currentToken = MutableStateFlow<EphemeralLiveToken?>(null)
    val currentToken: StateFlow<EphemeralLiveToken?> = _currentToken.asStateFlow()

    private var listenerJob: Job? = null
    private var setupSignal: CompletableDeferred<Result<Unit>>? = null

    @Volatile
    private var explicitClosing: Boolean = false

    val isConnected: Boolean
        get() = transport.isConnected

    suspend fun connect(
        sessionConfig: LiveSessionConfig,
        tools: List<LiveFunctionDeclaration> = emptyList(),
        useSavedResumptionHandle: Boolean = true,
        setupTimeoutMs: Long = 12_000L,
    ): Result<Unit> {
        explicitClosing = false
        val auth = authConfigProvider()
        if (!auth.isConfigured()) {
            return Result.failure(VoiceTransportException(VoiceError.Unconfigured()))
        }

        val targetResult = resolveEndpointTarget(auth)
        val target = targetResult.getOrElse { return Result.failure(it) }

        val setupWaiter = CompletableDeferred<Result<Unit>>()
        setupSignal = setupWaiter
        startCollectingTransportEvents()

        val wsResult = transport.connect(target)
        if (wsResult.isFailure) {
            setupSignal = null
            return Result.failure(wsResult.exceptionOrNull() ?: VoiceTransportException(VoiceError.NetworkDisconnected()))
        }

        val handle = if (useSavedResumptionHandle) _resumptionHandle.value else null
        val setupPayload = GeminiLiveProtocol.buildSetupJson(
            config = sessionConfig,
            resumptionHandle = handle,
            tools = tools,
        )
        val sent = transport.sendText(setupPayload)
        if (!sent) {
            setupSignal = null
            transport.close(1011, "Setup send failed")
            return Result.failure(VoiceTransportException(VoiceError.NetworkDisconnected("Failed to send Live setup frame.")))
        }

        return try {
            withTimeout(setupTimeoutMs) {
                setupWaiter.await()
            }
        } catch (t: Throwable) {
            setupSignal = null
            transport.close(1000, "Setup timeout")
            Result.failure(
                VoiceTransportException(
                    VoiceError.NetworkDisconnected("Timed out waiting for Gemini Live setupComplete."),
                    t,
                ),
            )
        }
    }

    suspend fun sendPcm16kMono(pcmBytes: ByteArray): Boolean {
        if (pcmBytes.isEmpty() || !transport.isConnected) return false
        return transport.sendText(GeminiLiveProtocol.buildRealtimeAudioJson(pcmBytes))
    }

    suspend fun sendActivityStart(): Boolean =
        if (transport.isConnected) transport.sendText(GeminiLiveProtocol.buildActivityStartJson()) else false

    suspend fun sendActivityEnd(): Boolean =
        if (transport.isConnected) transport.sendText(GeminiLiveProtocol.buildActivityEndJson()) else false

    suspend fun sendAudioStreamEnd(): Boolean =
        if (transport.isConnected) transport.sendText(GeminiLiveProtocol.buildAudioStreamEndJson()) else false

    suspend fun sendToolResponse(callId: String, name: String, resultPayload: JSONObject): Boolean =
        if (transport.isConnected) {
            transport.sendText(GeminiLiveProtocol.buildToolResponseJson(callId, name, resultPayload))
        } else {
            false
        }

    suspend fun disconnect(clearResumptionHandle: Boolean = false) {
        explicitClosing = true
        setupSignal?.complete(Result.failure(VoiceTransportException(VoiceError.NetworkDisconnected("Disconnected"))))
        setupSignal = null
        transport.close(1000, "Session stopped")
        listenerJob?.cancel()
        listenerJob = null
        if (clearResumptionHandle) {
            _resumptionHandle.value = null
        }
    }

    fun invalidateToken() {
        _currentToken.value = null
    }

    private fun startCollectingTransportEvents() {
        listenerJob?.cancel()
        listenerJob = scope.launch {
            transport.events.collect { event ->
                when (event) {
                    RealtimeTransportEvent.Connected -> Unit
                    is RealtimeTransportEvent.TextMessage -> handleIncomingJson(event.text)
                    is RealtimeTransportEvent.Closed -> {
                        val clean = explicitClosing || event.code == 1000
                        val err = when {
                            clean -> null
                            event.code == 1007 || event.code == 1008 -> VoiceError.ProtocolError(
                                code = event.code,
                                userMessage = event.reason.ifBlank { "Live session closed (code ${event.code})." },
                            )
                            event.code == 1011 || event.code == 1001 -> VoiceError.SessionExpired(
                                userMessage = event.reason.ifBlank { "Gemini Live session ended (code ${event.code})." },
                            )
                            else -> VoiceError.NetworkDisconnected(
                                userMessage = event.reason.ifBlank { "Live WebSocket closed (code ${event.code})." },
                            )
                        }
                        val waiter = setupSignal
                        if (waiter != null && !waiter.isCompleted) {
                            waiter.complete(Result.failure(VoiceTransportException(err ?: VoiceError.NetworkDisconnected())))
                        }
                        if (!explicitClosing) {
                            _events.tryEmit(LiveProviderEvent.Disconnected(err, clean))
                        }
                    }
                    is RealtimeTransportEvent.Failure -> {
                        val waiter = setupSignal
                        if (waiter != null && !waiter.isCompleted) {
                            waiter.complete(Result.failure(VoiceTransportException(event.error)))
                        }
                        if (!explicitClosing) {
                            _events.tryEmit(LiveProviderEvent.Disconnected(event.error, wasClean = false))
                        }
                    }
                }
            }
        }
    }

    private fun handleIncomingJson(rawJson: String) {
        val parsedEvents = GeminiLiveProtocol.parseServerMessage(rawJson)
        for (evt in parsedEvents) {
            when (evt) {
                GeminiLiveServerEvent.SetupComplete -> {
                    setupSignal?.complete(Result.success(Unit))
                    _events.tryEmit(LiveProviderEvent.Ready)
                }
                is GeminiLiveServerEvent.AudioChunk ->
                    _events.tryEmit(LiveProviderEvent.AudioOutput(evt.pcm16LeBytes, evt.sampleRateHz))
                is GeminiLiveServerEvent.InputTranscript ->
                    _events.tryEmit(LiveProviderEvent.InputTranscript(evt.text, evt.isInterim))
                is GeminiLiveServerEvent.OutputTranscript ->
                    _events.tryEmit(LiveProviderEvent.OutputTranscript(evt.text))
                is GeminiLiveServerEvent.ModelTextChunk ->
                    _events.tryEmit(LiveProviderEvent.ModelText(evt.text))
                GeminiLiveServerEvent.Interrupted ->
                    _events.tryEmit(LiveProviderEvent.Interrupted)
                GeminiLiveServerEvent.TurnComplete ->
                    _events.tryEmit(LiveProviderEvent.TurnComplete)
                is GeminiLiveServerEvent.InteractionStatusChanged ->
                    _events.tryEmit(LiveProviderEvent.InteractionStatusChanged(evt.status))
                is GeminiLiveServerEvent.ToolCallRequested ->
                    _events.tryEmit(LiveProviderEvent.ToolCallRequested(evt.calls))
                is GeminiLiveServerEvent.SessionResumptionUpdated ->
                    _resumptionHandle.value = if (evt.resumable) evt.newHandle else null
                is GeminiLiveServerEvent.GoAwayReceived ->
                    _events.tryEmit(LiveProviderEvent.GoAway(evt.timeLeft))
                is GeminiLiveServerEvent.ErrorEvent -> {
                    val waiter = setupSignal
                    if (waiter != null && !waiter.isCompleted) {
                        waiter.complete(Result.failure(VoiceTransportException(evt.error)))
                    }
                    _events.tryEmit(LiveProviderEvent.Disconnected(evt.error, wasClean = false))
                }
            }
        }
    }

    private suspend fun resolveEndpointTarget(auth: LiveAuthConfig): Result<RealtimeEndpointTarget> {
        return when (auth.activeMode) {
            LiveAuthMode.BACKEND_WEBSOCKET_RELAY -> {
                val headers = buildMap {
                    if (auth.backendBearerToken.isNotBlank()) {
                        put("Authorization", "Bearer ${auth.backendBearerToken.trim()}")
                    }
                }
                Result.success(RealtimeEndpointTarget(wsUrl = auth.backendLiveWsUrl.trim(), headers = headers))
            }

            LiveAuthMode.EPHEMERAL_TOKEN_BACKEND -> {
                val now = clockMs()
                val cached = _currentToken.value
                val token = if (cached != null && !cached.isExpiredOrExpiring(now)) {
                    cached
                } else {
                    val fetched = tokenProvider.fetchToken(auth).getOrElse { return Result.failure(it) }
                    _currentToken.value = fetched
                    fetched
                }

                val baseWs = token.wsEndpointOverride
                    ?: "${auth.directWsBaseUrl.trimEnd('/')}/ws/google.ai.generativelanguage.v1beta.GenerativeService.BidiGenerateContentConstrained"
                val separator = if ('?' in baseWs) '&' else '?'
                val encodedToken = URLEncoder.encode(token.token, StandardCharsets.UTF_8.name())
                Result.success(
                    RealtimeEndpointTarget(
                        wsUrl = "$baseWs${separator}access_token=$encodedToken",
                        headers = mapOf("Authorization" to "Token ${token.token}"),
                    ),
                )
            }

            LiveAuthMode.LOCAL_DEV_DIRECT -> {
                val baseWs = "${auth.directWsBaseUrl.trimEnd('/')}/ws/google.ai.generativelanguage.v1beta.GenerativeService.BidiGenerateContent"
                Result.success(
                    RealtimeEndpointTarget(
                        wsUrl = baseWs,
                        headers = mapOf("x-goog-api-key" to auth.localDevApiKey.trim()),
                    ),
                )
            }

            LiveAuthMode.UNCONFIGURED ->
                Result.failure(VoiceTransportException(VoiceError.Unconfigured()))
        }
    }
}
