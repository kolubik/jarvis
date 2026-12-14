package com.jarvis.core.ai

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

enum class ProviderConnectionStatus(val label: String) {
    READY("Ready"),
    CONNECTING("Connecting"),
    STREAMING("Streaming"),
    OFFLINE("Offline"),
    ERROR("Error"),
    UNCONFIGURED("Not Configured"),
}

data class ModelManagerState(
    val selectedModel: AiModelDescriptor = GeminiModelCatalog.findById(GeminiModelCatalog.DEFAULT_MODEL_ID),
    val availableModels: List<AiModelDescriptor> = GeminiModelCatalog.MODELS,
    val generationConfig: AiGenerationConfig = AiGenerationConfig(),
    val transportMode: AiProviderType = AiProviderType.GEMINI_DIRECT_DEV,
    val transportSummary: String = "",
    val connectionStatus: ProviderConnectionStatus = ProviderConnectionStatus.UNCONFIGURED,
    val isConfigured: Boolean = false,
    val lastError: AiGatewayError? = null,
    val lastUsage: AiUsageMetadata? = null,
)

class ModelManager(
    initialTransportConfig: AiTransportConfig,
    availableModels: List<AiModelDescriptor> = GeminiModelCatalog.MODELS,
) {
    private val models = availableModels.ifEmpty { GeminiModelCatalog.MODELS }
    private var transportConfig = initialTransportConfig

    private val _state = MutableStateFlow(createInitialState(initialTransportConfig, models))
    val state: StateFlow<ModelManagerState> = _state.asStateFlow()

    fun currentConfig(): AiGenerationConfig = _state.value.generationConfig

    fun currentTransportConfig(): AiTransportConfig = transportConfig

    fun selectModel(modelId: String) {
        val model = models.firstOrNull { it.id == modelId } ?: return
        _state.update { current ->
            val currentLevel = current.generationConfig.thinkingLevel
            val resolvedLevel = if (currentLevel in model.supportedThinkingLevels) {
                currentLevel
            } else {
                model.defaultThinkingLevel
            }
            val resolvedStreaming = current.generationConfig.streamingEnabled && model.supportsStreaming
            current.copy(
                selectedModel = model,
                generationConfig = current.generationConfig.copy(
                    modelId = model.id,
                    thinkingLevel = resolvedLevel,
                    streamingEnabled = resolvedStreaming,
                ),
            )
        }
    }

    fun setThinkingLevel(level: ThinkingLevelOption) {
        _state.update { current ->
            val allowed = current.selectedModel.supportedThinkingLevels
            val resolved = if (level in allowed) level else current.selectedModel.defaultThinkingLevel
            current.copy(
                generationConfig = current.generationConfig.copy(thinkingLevel = resolved),
            )
        }
    }

    fun setStreamingEnabled(enabled: Boolean) {
        _state.update { current ->
            current.copy(
                generationConfig = current.generationConfig.copy(
                    streamingEnabled = enabled && current.selectedModel.supportsStreaming,
                ),
            )
        }
    }

    fun setMaxOutputTokens(maxTokens: Int?) {
        _state.update { current ->
            val clean = if (current.selectedModel.supportsMaxOutputTokens) {
                maxTokens?.coerceIn(64, 8192)
            } else {
                null
            }
            current.copy(
                generationConfig = current.generationConfig.copy(maxOutputTokens = clean),
            )
        }
    }

    fun setTimeoutMs(timeoutMs: Long) {
        _state.update { current ->
            current.copy(
                generationConfig = current.generationConfig.copy(
                    timeoutMs = timeoutMs.coerceIn(5_000L, 120_000L),
                ),
            )
        }
    }

    fun updateTransportConfig(config: AiTransportConfig) {
        transportConfig = config
        val configured = config.isConfigured()
        _state.update { current ->
            current.copy(
                transportMode = config.activeMode,
                transportSummary = config.redactedSummary(),
                isConfigured = configured,
                connectionStatus = if (configured) ProviderConnectionStatus.READY else ProviderConnectionStatus.UNCONFIGURED,
            )
        }
    }

    fun markStatus(status: ProviderConnectionStatus, clearError: Boolean = true) {
        _state.update { current ->
            current.copy(
                connectionStatus = status,
                lastError = if (clearError) null else current.lastError,
            )
        }
    }

    fun recordError(error: AiGatewayError) {
        val status = when (error) {
            is AiGatewayError.Unconfigured -> ProviderConnectionStatus.UNCONFIGURED
            is AiGatewayError.Cancelled -> if (transportConfig.isConfigured()) ProviderConnectionStatus.READY else ProviderConnectionStatus.UNCONFIGURED
            else -> ProviderConnectionStatus.ERROR
        }
        _state.update { current ->
            current.copy(
                connectionStatus = status,
                lastError = if (error is AiGatewayError.Cancelled) null else error,
            )
        }
    }

    fun recordUsage(usage: AiUsageMetadata?) {
        if (usage == null) return
        _state.update { it.copy(lastUsage = usage) }
    }

    private fun createInitialState(
        config: AiTransportConfig,
        models: List<AiModelDescriptor>,
    ): ModelManagerState {
        val defaultModel = models.firstOrNull { it.id == GeminiModelCatalog.DEFAULT_MODEL_ID } ?: models.first()
        val configured = config.isConfigured()
        return ModelManagerState(
            selectedModel = defaultModel,
            availableModels = models,
            generationConfig = AiGenerationConfig(
                modelId = defaultModel.id,
                thinkingLevel = defaultModel.defaultThinkingLevel,
                streamingEnabled = defaultModel.supportsStreaming,
            ),
            transportMode = config.activeMode,
            transportSummary = config.redactedSummary(),
            connectionStatus = if (configured) ProviderConnectionStatus.READY else ProviderConnectionStatus.UNCONFIGURED,
            isConfigured = configured,
        )
    }
}
