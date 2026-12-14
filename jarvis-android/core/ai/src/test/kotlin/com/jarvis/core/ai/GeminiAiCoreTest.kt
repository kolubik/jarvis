package com.jarvis.core.ai

import com.sun.net.httpserver.HttpServer
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.io.IOException
import java.net.InetSocketAddress
import java.net.SocketTimeoutException
import java.nio.charset.StandardCharsets

class GeminiAiCoreTest {

    @Test
    fun successfulUnaryConversationAndPayloadVerification() = runBlocking {
        var capturedRequestJson = ""
        val fakeTransport = object : GeminiHttpTransport {
            override suspend fun executeUnary(spec: HttpRequestSpec): Result<Pair<Int, String>> {
                capturedRequestJson = spec.bodyJson
                val responseJson = """
                    {
                      "candidates": [
                        {
                          "content": {
                            "parts": [
                              {"text": "Internal thought", "thought": true},
                              {"text": "Core diagnostics green."}
                            ]
                          },
                          "finishReason": "STOP"
                        }
                      ],
                      "usageMetadata": {
                        "promptTokenCount": 14,
                        "candidatesTokenCount": 5,
                        "totalTokenCount": 19
                      }
                    }
                """.trimIndent()
                return Result.success(200 to responseJson)
            }

            override fun executeSseStream(
                spec: HttpRequestSpec,
                onSseDataLine: suspend (String) -> Unit,
            ): Flow<HttpStreamResult> = flow {}
        }

        val modelManager = ModelManager(AiTransportConfig(localDevApiKey = "test-local-key"))
        modelManager.setStreamingEnabled(false)
        modelManager.setThinkingLevel(ThinkingLevelOption.HIGH)

        val contextManager = ConversationContextManager()
        val adapter = GeminiProviderAdapter({ modelManager.currentTransportConfig() }, fakeTransport)
        val gateway = DefaultAiGateway(adapter, contextManager, modelManager)

        val completed = gateway.generateTurn("Status check")

        assertEquals("Core diagnostics green.", completed.fullText)
        assertEquals(19, completed.usage?.totalTokens)
        assertEquals(2, contextManager.turnCount())
        assertEquals(ProviderConnectionStatus.READY, modelManager.state.value.connectionStatus)

        val sent = JSONObject(capturedRequestJson)
        assertTrue(sent.has("systemInstruction"))
        val genConfig = sent.getJSONObject("generationConfig")
        assertEquals("HIGH", genConfig.getJSONObject("thinkingConfig").getString("thinkingLevel"))
        assertFalse(genConfig.has("thinkingBudget"))
        assertFalse(genConfig.has("temperature"))
    }

    @Test
    fun realHttpLoopbackSseStreamingDeliversDeltasAndUsage() = runBlocking {
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        var capturedAuthHeader: String? = null
        var capturedPath: String? = null

        server.createContext("/v1/ai/stream") { exchange ->
            capturedPath = exchange.requestURI.path
            capturedAuthHeader = exchange.requestHeaders.getFirst("Authorization")
            exchange.requestBody.readBytes()

            exchange.responseHeaders.add("Content-Type", "text/event-stream; charset=utf-8")
            exchange.sendResponseHeaders(200, 0)
            exchange.responseBody.use { os ->
                val events = listOf(
                    """data: {"candidates":[{"content":{"parts":[{"text":"Orbital "}]} }]}""" + "\n\n",
                    """data: {"candidates":[{"content":{"parts":[{"text":"matrix nominal."}]}, "finishReason":"STOP"}], "usageMetadata":{"promptTokenCount":10,"candidatesTokenCount":4,"totalTokenCount":14}}""" + "\n\n",
                )
                for (evt in events) {
                    os.write(evt.toByteArray(StandardCharsets.UTF_8))
                    os.flush()
                }
            }
        }
        server.start()

        try {
            val baseUrl = "http://127.0.0.1:${server.address.port}"
            val modelManager = ModelManager(
                AiTransportConfig(
                    backendBaseUrl = baseUrl,
                    backendBearerToken = "session-token-123",
                ),
            )
            val contextManager = ConversationContextManager()
            val adapter = GeminiProviderAdapter({ modelManager.currentTransportConfig() })
            val gateway = DefaultAiGateway(adapter, contextManager, modelManager)

            val events = gateway.streamTurn("Stream check").toList()

            assertEquals("/v1/ai/stream", capturedPath)
            assertEquals("Bearer session-token-123", capturedAuthHeader)

            val deltas = events.filterIsInstance<AiStreamEvent.Delta>().map { it.textChunk }
            assertEquals(listOf("Orbital ", "matrix nominal."), deltas)

            val completed = events.filterIsInstance<AiStreamEvent.Completed>().single()
            assertEquals("Orbital matrix nominal.", completed.fullText)
            assertEquals(14, completed.usage?.totalTokens)
            assertEquals(14, modelManager.state.value.lastUsage?.totalTokens)
            assertEquals(2, contextManager.turnCount())
        } finally {
            server.stop(0)
        }
    }

    @Test
    fun emptyPromptIsRejectedWithoutCallingProviderOrMutatingContext() = runBlocking {
        var providerCalled = false
        val fakeTransport = object : GeminiHttpTransport {
            override suspend fun executeUnary(spec: HttpRequestSpec): Result<Pair<Int, String>> {
                providerCalled = true
                return Result.success(200 to "{}")
            }

            override fun executeSseStream(
                spec: HttpRequestSpec,
                onSseDataLine: suspend (String) -> Unit,
            ): Flow<HttpStreamResult> {
                providerCalled = true
                return flow {}
            }
        }

        val modelManager = ModelManager(AiTransportConfig(localDevApiKey = "test-key"))
        val contextManager = ConversationContextManager()
        val gateway = DefaultAiGateway(
            GeminiProviderAdapter({ modelManager.currentTransportConfig() }, fakeTransport),
            contextManager,
            modelManager,
        )

        try {
            gateway.streamTurn("   \n  ").toList()
            fail("Expected AiGatewayException for blank prompt")
        } catch (ex: AiGatewayException) {
            assertTrue(ex.error is AiGatewayError.EmptyPrompt)
        }

        assertFalse(providerCalled)
        assertEquals(0, contextManager.turnCount())
    }

    @Test
    fun networkFailureAndTimeoutAreNormalizedSafely() = runBlocking {
        val ioFailureTransport = object : GeminiHttpTransport {
            override suspend fun executeUnary(spec: HttpRequestSpec): Result<Pair<Int, String>> =
                Result.failure(IOException("DNS lookup failed"))

            override fun executeSseStream(
                spec: HttpRequestSpec,
                onSseDataLine: suspend (String) -> Unit,
            ): Flow<HttpStreamResult> = flow {
                throw IOException("Connection reset by peer")
            }
        }

        val modelManager = ModelManager(AiTransportConfig(localDevApiKey = "test-key"))
        val contextManager = ConversationContextManager()
        val gateway = DefaultAiGateway(
            GeminiProviderAdapter({ modelManager.currentTransportConfig() }, ioFailureTransport),
            contextManager,
            modelManager,
        )

        try {
            gateway.streamTurn("Check link").toList()
            fail("Expected NetworkFailure")
        } catch (ex: AiGatewayException) {
            assertTrue(ex.error is AiGatewayError.NetworkFailure)
            assertTrue(ex.error.retryable)
        }

        val timeoutTransport = object : GeminiHttpTransport {
            override suspend fun executeUnary(spec: HttpRequestSpec): Result<Pair<Int, String>> =
                Result.failure(SocketTimeoutException("Read timed out"))

            override fun executeSseStream(
                spec: HttpRequestSpec,
                onSseDataLine: suspend (String) -> Unit,
            ): Flow<HttpStreamResult> = flow {
                throw SocketTimeoutException("Read timed out")
            }
        }
        val timeoutGateway = DefaultAiGateway(
            GeminiProviderAdapter({ modelManager.currentTransportConfig() }, timeoutTransport),
            contextManager,
            modelManager,
        )

        try {
            timeoutGateway.streamTurn("Check timeout").toList()
            fail("Expected Timeout")
        } catch (ex: AiGatewayException) {
            assertTrue(ex.error is AiGatewayError.Timeout)
        }
        assertEquals(0, contextManager.turnCount())
    }

    @Test
    fun invalidCredentials401AndRateLimit429FromHttpLoopbackMapCleanly() = runBlocking {
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        server.createContext("/v1/ai/stream") { exchange ->
            val auth = exchange.requestHeaders.getFirst("Authorization")
            exchange.requestBody.readBytes()
            if (auth == "Bearer bad-token") {
                val body = """{"error":{"code":401,"message":"Invalid credentials AIzaSySecretKeyLeak123456789012345"}}"""
                val bytes = body.toByteArray(StandardCharsets.UTF_8)
                exchange.sendResponseHeaders(401, bytes.size.toLong())
                exchange.responseBody.use { it.write(bytes) }
            } else {
                val body = """{"error":{"code":429,"message":"Quota exceeded for model"}}"""
                val bytes = body.toByteArray(StandardCharsets.UTF_8)
                exchange.responseHeaders.add("Retry-After", "12")
                exchange.sendResponseHeaders(429, bytes.size.toLong())
                exchange.responseBody.use { it.write(bytes) }
            }
        }
        server.start()

        try {
            val baseUrl = "http://127.0.0.1:${server.address.port}"
            val modelManager = ModelManager(
                AiTransportConfig(backendBaseUrl = baseUrl, backendBearerToken = "bad-token"),
            )
            val contextManager = ConversationContextManager()
            val gateway = DefaultAiGateway(
                GeminiProviderAdapter({ modelManager.currentTransportConfig() }),
                contextManager,
                modelManager,
            )

            try {
                gateway.streamTurn("Unauthorized check").toList()
                fail("Expected Unauthorized error")
            } catch (ex: AiGatewayException) {
                assertTrue(ex.error is AiGatewayError.Unauthorized)
                assertFalse(ex.error.userMessage.contains("AIzaSySecretKeyLeak"))
                assertTrue(ex.error.userMessage.contains("[REDACTED_KEY]"))
            }

            modelManager.updateTransportConfig(
                AiTransportConfig(backendBaseUrl = baseUrl, backendBearerToken = "rate-limit-token"),
            )

            try {
                gateway.streamTurn("Rate limit check").toList()
                fail("Expected RateLimited error")
            } catch (ex: AiGatewayException) {
                val rate = ex.error as? AiGatewayError.RateLimited
                assertNotNull(rate)
                assertEquals(12, rate?.retryAfterSeconds)
                assertTrue(rate!!.retryable)
            }
        } finally {
            server.stop(0)
        }
    }

    @Test
    fun cancellationAbortsStreamCleanlyWithoutCorruptingContext() = runBlocking {
        val started = CompletableDeferred<Unit>()
        val slowTransport = object : GeminiHttpTransport {
            override suspend fun executeUnary(spec: HttpRequestSpec): Result<Pair<Int, String>> =
                Result.success(200 to "{}")

            override fun executeSseStream(
                spec: HttpRequestSpec,
                onSseDataLine: suspend (String) -> Unit,
            ): Flow<HttpStreamResult> = flow {
                onSseDataLine("""{"candidates":[{"content":{"parts":[{"text":"First chunk"}]}}]}""")
                delay(10_000L)
            }
        }

        val modelManager = ModelManager(AiTransportConfig(localDevApiKey = "test-key"))
        val contextManager = ConversationContextManager()
        val gateway = DefaultAiGateway(
            GeminiProviderAdapter({ modelManager.currentTransportConfig() }, slowTransport),
            contextManager,
            modelManager,
        )

        val collectedChunks = mutableListOf<String>()
        var cancelledCaught = false
        val job = launch {
            try {
                gateway.streamTurn("Slow turn").collect { evt ->
                    if (evt is AiStreamEvent.Delta) {
                        collectedChunks.add(evt.textChunk)
                        started.complete(Unit)
                    }
                }
            } catch (ce: CancellationException) {
                cancelledCaught = true
                throw ce
            }
        }

        started.await()
        job.cancel()
        job.join()

        assertTrue(cancelledCaught)
        assertEquals(listOf("First chunk"), collectedChunks)
        assertEquals(0, contextManager.turnCount())
        assertEquals(ProviderConnectionStatus.READY, modelManager.state.value.connectionStatus)
    }

    @Test
    fun contextTrimmingSecretRedactionAndModelCapabilityClamping() = runBlocking {
        val memoryProvider = object : LongTermMemoryProvider {
            override suspend fun recallRelevantContext(query: String, limit: Int): List<MemoryContextSnippet> =
                listOf(MemoryContextSnippet("Workspace", "Prefer concise Kotlin snippets"))
        }
        val contextManager = ConversationContextManager(
            initialConfig = ConversationContextConfig(maxTurns = 4, maxContextChars = 80),
            memoryProvider = memoryProvider,
        )

        contextManager.appendUserMessage("First turn question about system health")
        contextManager.appendModelMessage("First turn response")
        contextManager.appendUserMessage("Second question Bearer abc.def.ghi and AIzaSyA1B2C3D4E5F6G7H8I9J0K1L2M3N4")
        contextManager.appendModelMessage("Second response ok")

        val outbound = contextManager.buildMessagesForRequest("Final query now")
        assertTrue(outbound.size <= 4)
        assertEquals(AiMessageRole.USER, outbound.first().role)
        assertEquals("Final query now", outbound.last().text)
        assertFalse(outbound.any { it.text.contains("AIzaSyA1B2") })
        assertFalse(outbound.any { it.text.contains("abc.def.ghi") })

        val sys = contextManager.buildSystemInstruction("Kotlin")
        assertTrue(sys.contains("Prefer concise Kotlin snippets"))

        val modelManager = ModelManager(AiTransportConfig(localDevApiKey = "dev-key"))
        modelManager.selectModel("gemini-4-hydrogen")
        modelManager.setThinkingLevel(ThinkingLevelOption.XHIGH)
        assertEquals(ThinkingLevelOption.XHIGH, modelManager.currentConfig().thinkingLevel)

        // Carbon does not support XHIGH, so ModelManager clamps back to Carbon's default (MEDIUM)
        modelManager.selectModel("gemini-4-carbon")
        assertEquals(ThinkingLevelOption.MEDIUM, modelManager.currentConfig().thinkingLevel)
    }
}
