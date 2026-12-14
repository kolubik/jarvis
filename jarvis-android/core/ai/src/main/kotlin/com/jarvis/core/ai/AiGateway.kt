package com.jarvis.core.ai

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.withTimeout

interface AiProviderAdapter {
    val providerId: String
    fun supportedModels(): List<AiModelDescriptor>
    fun generate(request: AiGatewayRequest): Flow<AiStreamEvent>
}

interface AiGateway {
    fun streamTurn(userPrompt: String): Flow<AiStreamEvent>
    suspend fun generateTurn(userPrompt: String): AiStreamEvent.Completed
}

class DefaultAiGateway(
    private val adapter: AiProviderAdapter,
    private val contextManager: ConversationContextManager,
    private val modelManager: ModelManager,
) : AiGateway {

    override fun streamTurn(userPrompt: String): Flow<AiStreamEvent> = flow {
        val cleanPrompt = userPrompt.trim()
        if (cleanPrompt.isEmpty()) {
            val err = AiGatewayError.EmptyPrompt
            modelManager.recordError(err)
            throw AiGatewayException(err)
        }

        val transport = modelManager.currentTransportConfig()
        if (!transport.isConfigured()) {
            val err = AiGatewayError.Unconfigured()
            modelManager.recordError(err)
            throw AiGatewayException(err)
        }

        val genConfig = modelManager.currentConfig()
        val systemInstruction = contextManager.buildSystemInstruction(cleanPrompt)
        val outboundMessages = contextManager.buildMessagesForRequest(cleanPrompt)

        val request = AiGatewayRequest(
            systemInstruction = systemInstruction,
            messages = outboundMessages,
            config = genConfig,
        )

        modelManager.markStatus(ProviderConnectionStatus.CONNECTING)

        var accumulated = StringBuilder()
        var completedEvent: AiStreamEvent.Completed? = null

        try {
            withTimeout(genConfig.timeoutMs) {
                adapter.generate(request)
                    .onEach { event ->
                        when (event) {
                            is AiStreamEvent.Delta -> {
                                modelManager.markStatus(ProviderConnectionStatus.STREAMING, clearError = false)
                                accumulated.append(event.textChunk)
                            }
                            is AiStreamEvent.Completed -> {
                                completedEvent = event
                            }
                        }
                    }
                    .collect { event ->
                        emit(event)
                    }
            }

            val finalText = completedEvent?.fullText?.takeIf { it.isNotBlank() }
                ?: accumulated.toString()

            contextManager.appendUserMessage(cleanPrompt)
            if (finalText.isNotBlank()) {
                contextManager.appendModelMessage(finalText)
            }
            modelManager.recordUsage(completedEvent?.usage)
            modelManager.markStatus(ProviderConnectionStatus.READY)
        } catch (timeout: TimeoutCancellationException) {
            val err = AiGatewayError.Timeout()
            modelManager.recordError(err)
            throw AiGatewayException(err, timeout)
        } catch (cancel: CancellationException) {
            modelManager.recordError(AiGatewayError.Cancelled)
            throw cancel
        } catch (gw: AiGatewayException) {
            modelManager.recordError(gw.error)
            throw gw
        } catch (t: Throwable) {
            val err = AiGatewayError.ProviderFailure(userMessage = t.message ?: "Unexpected failure")
            modelManager.recordError(err)
            throw AiGatewayException(err, t)
        }
    }.catch { throwable ->
        if (throwable is CancellationException || throwable is AiGatewayException) {
            throw throwable
        }
        val err = AiGatewayError.ProviderFailure(userMessage = throwable.message ?: "Unexpected provider failure")
        modelManager.recordError(err)
        throw AiGatewayException(err, throwable)
    }

    override suspend fun generateTurn(userPrompt: String): AiStreamEvent.Completed {
        var lastCompleted: AiStreamEvent.Completed? = null
        val deltas = StringBuilder()
        streamTurn(userPrompt).collect { event ->
            when (event) {
                is AiStreamEvent.Delta -> deltas.append(event.textChunk)
                is AiStreamEvent.Completed -> lastCompleted = event
            }
        }
        return lastCompleted ?: AiStreamEvent.Completed(fullText = deltas.toString())
    }
}
