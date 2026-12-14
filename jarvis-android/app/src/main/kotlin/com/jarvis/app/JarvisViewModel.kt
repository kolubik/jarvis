package com.jarvis.app

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.jarvis.app.voice.AndroidAudioInputController
import com.jarvis.app.voice.AndroidAudioOutputController
import com.jarvis.app.voice.AndroidAudioSessionManager
import com.jarvis.core.ai.AiTransportConfig
import com.jarvis.core.ai.ConversationContextManager
import com.jarvis.core.ai.DefaultAiGateway
import com.jarvis.core.ai.GeminiProviderAdapter
import com.jarvis.core.ai.ModelManager
import com.jarvis.core.state.JarvisStateController
import com.jarvis.core.voice.GeminiLiveProvider
import com.jarvis.core.voice.LiveAuthConfig
import com.jarvis.core.voice.VoiceEngine
import com.jarvis.core.voice.VoiceSessionOrchestrator
import kotlinx.coroutines.launch

class JarvisViewModel(application: Application) : AndroidViewModel(application) {
    private val transportConfig = AiTransportConfig(
        backendBaseUrl = BuildConfig.JARVIS_AI_BACKEND_URL,
        backendBearerToken = BuildConfig.JARVIS_AI_BACKEND_TOKEN,
        localDevApiKey = if (BuildConfig.DEBUG) BuildConfig.JARVIS_LOCAL_DEV_GEMINI_KEY else "",
    )
    private val liveAuthConfig = LiveAuthConfig(
        backendBaseUrl = BuildConfig.JARVIS_AI_BACKEND_URL,
        backendBearerToken = BuildConfig.JARVIS_AI_BACKEND_TOKEN,
        backendLiveWsUrl = BuildConfig.JARVIS_LIVE_WS_URL,
        localDevApiKey = if (BuildConfig.DEBUG) BuildConfig.JARVIS_LOCAL_DEV_GEMINI_KEY else "",
    )

    private val modelManager = ModelManager(initialTransportConfig = transportConfig)
    private val contextManager = ConversationContextManager()
    private val geminiAdapter = GeminiProviderAdapter(
        transportConfigProvider = { modelManager.currentTransportConfig() },
    )
    private val aiGateway = DefaultAiGateway(
        adapter = geminiAdapter,
        contextManager = contextManager,
        modelManager = modelManager,
    )

    private val audioInputController = AndroidAudioInputController(application)
    private val audioOutputController = AndroidAudioOutputController()
    private lateinit var voiceOrchestrator: VoiceSessionOrchestrator
    private val audioSessionManager = AndroidAudioSessionManager(
        context = application,
        onExternalFocusLoss = {
            if (::voiceOrchestrator.isInitialized) {
                viewModelScope.launch {
                    voiceOrchestrator.interruptAssistantSpeech()
                    voiceOrchestrator.setMuted(true)
                }
            }
        },
    )

    private val voiceEngine = VoiceEngine(
        inputController = audioInputController,
        outputController = audioOutputController,
        sessionManager = audioSessionManager,
    )
    private val liveProvider = GeminiLiveProvider(
        authConfigProvider = { liveAuthConfig },
    )

    init {
        voiceOrchestrator = VoiceSessionOrchestrator(
            voiceEngine = voiceEngine,
            liveProvider = liveProvider,
            audioSessionManager = audioSessionManager,
            authConfigProvider = { liveAuthConfig },
        )
    }

    val controller = JarvisStateController(
        modelManager = modelManager,
        contextManager = contextManager,
        aiGateway = aiGateway,
        voiceOrchestrator = voiceOrchestrator,
    )

    override fun onCleared() {
        controller.dispose()
        super.onCleared()
    }
}
