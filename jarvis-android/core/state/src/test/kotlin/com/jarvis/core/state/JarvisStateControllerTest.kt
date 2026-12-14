package com.jarvis.core.state

import com.jarvis.core.ai.AiGateway
import com.jarvis.core.ai.AiGatewayError
import com.jarvis.core.ai.AiGatewayException
import com.jarvis.core.ai.AiStreamEvent
import com.jarvis.core.ai.AiTransportConfig
import com.jarvis.core.ai.AiUsageMetadata
import com.jarvis.core.ai.ConversationContextManager
import com.jarvis.core.ai.ModelManager
import com.jarvis.core.ai.ThinkingLevelOption
import com.jarvis.core.domain.ActivityKind
import com.jarvis.core.domain.ConnectionStatus
import com.jarvis.core.domain.ContentLoadState
import com.jarvis.core.domain.CoreState
import com.jarvis.core.domain.MemoryCategory
import com.jarvis.core.domain.MessageSender
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class JarvisStateControllerTest {

    private fun newController(aiGateway: AiGateway? = null): JarvisStateController =
        JarvisStateController(
            scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined),
            enableAudioLoop = false,
            modelManager = ModelManager(AiTransportConfig(localDevApiKey = "unit-test-key")),
            contextManager = ConversationContextManager(),
            aiGateway = aiGateway,
        )

    @Test
    fun setCoreStateUpdatesTelemetryForOfflineAndError() {
        val controller = newController()
        controller.setCoreState(CoreState.OFFLINE)
        assertEquals(ConnectionStatus.OFFLINE, controller.uiState.value.telemetry.aiConnection)

        controller.setCoreState(CoreState.ERROR)
        assertEquals(ConnectionStatus.DEGRADED, controller.uiState.value.telemetry.aiConnection)

        controller.dispose()
    }

    @Test
    fun sensitiveToolTriggersConfirmationAndLogsAuditDecision() {
        val controller = newController()
        controller.triggerToolSimulation("connectivity_panel")

        assertEquals(CoreState.CONFIRMATION, controller.uiState.value.coreState)
        assertNotNull(controller.uiState.value.activeConfirmation)

        controller.rejectConfirmation()
        assertNull(controller.uiState.value.activeConfirmation)
        assertEquals(CoreState.IDLE, controller.uiState.value.coreState)
        assertTrue(
            controller.uiState.value.activityEvents.any {
                it.kind == ActivityKind.SECURITY && it.title.startsWith("Denied:")
            },
        )
        controller.dispose()
    }

    @Test
    fun memoryCrudAndFiltersWorkDeterministically() {
        val controller = newController()
        val initialCount = controller.uiState.value.memoryEntries.size

        controller.addMemoryEntry("Test Anchor", "Filament verification detail", MemoryCategory.PROJECTS)
        assertEquals(initialCount + 1, controller.uiState.value.memoryEntries.size)

        controller.setMemorySearchQuery("Filament verification")
        assertEquals(1, controller.uiState.value.filteredMemoryEntries.size)

        val addedId = controller.uiState.value.filteredMemoryEntries.first().id
        controller.deleteMemoryEntry(addedId)
        controller.setMemorySearchQuery("")
        assertEquals(initialCount, controller.uiState.value.memoryEntries.size)

        controller.setMemoryLoadState(ContentLoadState.EMPTY)
        assertEquals(ContentLoadState.EMPTY, controller.uiState.value.memoryLoadState)
        controller.dispose()
    }

    @Test
    fun liveAiGatewayStreamsAndSupportsErrorRetryAndClear() = runBlocking {
        var shouldFail = true
        val fakeGateway = object : AiGateway {
            override fun streamTurn(userPrompt: String): Flow<AiStreamEvent> = flow {
                if (shouldFail) {
                    throw AiGatewayException(AiGatewayError.RateLimited(retryAfterSeconds = 5))
                }
                emit(AiStreamEvent.Delta("Hello "))
                emit(AiStreamEvent.Delta("Operator."))
                emit(
                    AiStreamEvent.Completed(
                        fullText = "Hello Operator.",
                        finishReason = "STOP",
                        usage = AiUsageMetadata(totalTokens = 42),
                    ),
                )
            }

            override suspend fun generateTurn(userPrompt: String): AiStreamEvent.Completed =
                AiStreamEvent.Completed("Hello Operator.")
        }

        val controller = newController(fakeGateway)
        assertTrue(controller.uiState.value.messages.isEmpty())
        assertEquals(ConnectionStatus.LIVE_AI_READY, controller.uiState.value.telemetry.aiConnection)

        // Attempt 1 fails -> sets error state & lastFailedPrompt
        controller.submitPrompt("Test live turn")
        delay(30L)
        assertFalse(controller.uiState.value.isAiGenerating)
        assertEquals(CoreState.ERROR, controller.uiState.value.coreState)
        assertEquals("Test live turn", controller.uiState.value.lastFailedPrompt)
        assertTrue(controller.uiState.value.messages.last().isError)

        // Retry succeeds cleanly without duplicating the USER prompt
        shouldFail = false
        controller.retryLastFailedPrompt()
        delay(30L)

        assertFalse(controller.uiState.value.isAiGenerating)
        assertEquals(CoreState.IDLE, controller.uiState.value.coreState)
        assertNull(controller.uiState.value.aiErrorMessage)
        assertNull(controller.uiState.value.lastFailedPrompt)
        assertEquals(2, controller.uiState.value.messages.size)
        assertEquals(MessageSender.USER, controller.uiState.value.messages[0].sender)
        assertEquals("Hello Operator.", controller.uiState.value.messages[1].content)
        assertEquals(42, controller.uiState.value.messages[1].totalTokens)

        // Clear conversation resets messages
        controller.clearConversation()
        assertTrue(controller.uiState.value.messages.isEmpty())
        controller.dispose()
    }

    @Test
    fun cancellingInFlightAiGenerationResetsUiCleanly() = runBlocking {
        val streamStarted = CompletableDeferred<Unit>()
        val slowGateway = object : AiGateway {
            override fun streamTurn(userPrompt: String): Flow<AiStreamEvent> = flow {
                emit(AiStreamEvent.Delta("Partial answer"))
                streamStarted.complete(Unit)
                delay(10_000L)
            }

            override suspend fun generateTurn(userPrompt: String): AiStreamEvent.Completed =
                AiStreamEvent.Completed("")
        }

        val controller = newController(slowGateway)
        controller.submitPrompt("Cancelable turn")
        streamStarted.await()
        assertTrue(controller.uiState.value.isAiGenerating)

        controller.cancelAiGeneration()
        delay(30L)

        assertFalse(controller.uiState.value.isAiGenerating)
        assertEquals(CoreState.IDLE, controller.uiState.value.coreState)
        assertTrue(controller.uiState.value.messages.last().content.contains("[Generation cancelled]"))

        // Model & context controls propagate cleanly
        controller.selectAiModel("gemini-4-carbon")
        controller.setAiThinkingLevel(ThinkingLevelOption.XHIGH)
        assertEquals(ThinkingLevelOption.MEDIUM, controller.uiState.value.modelManagerState.generationConfig.thinkingLevel)

        controller.setContextMaxTurns(20)
        assertEquals(20, controller.uiState.value.contextMaxTurns)
        controller.dispose()
    }
}
