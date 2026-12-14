package com.jarvis.core.ai

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.isActive
import java.io.BufferedReader
import java.io.IOException
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.SocketTimeoutException
import java.net.URL
import java.nio.charset.StandardCharsets

data class HttpRequestSpec(
    val url: String,
    val headers: Map<String, String>,
    val bodyJson: String,
    val timeoutMs: Int,
)

sealed interface HttpStreamResult {
    data class HttpError(
        val statusCode: Int,
        val body: String,
        val retryAfterSeconds: Int?,
    ) : HttpStreamResult
}

interface GeminiHttpTransport {
    suspend fun executeUnary(spec: HttpRequestSpec): Result<Pair<Int, String>>

    fun executeSseStream(
        spec: HttpRequestSpec,
        onSseDataLine: suspend (String) -> Unit,
    ): Flow<HttpStreamResult>
}

class HttpUrlConnectionGeminiTransport : GeminiHttpTransport {

    override suspend fun executeUnary(spec: HttpRequestSpec): Result<Pair<Int, String>> {
        var conn: HttpURLConnection? = null
        return try {
            conn = openPostConnection(spec)
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else (conn.errorStream ?: conn.inputStream)
            val body = stream?.use { it.bufferedReader(StandardCharsets.UTF_8).readText() } ?: ""
            Result.success(code to body)
        } catch (ce: CancellationException) {
            conn?.disconnect()
            throw ce
        } catch (t: Throwable) {
            Result.failure(t)
        } finally {
            conn?.disconnect()
        }
    }

    override fun executeSseStream(
        spec: HttpRequestSpec,
        onSseDataLine: suspend (String) -> Unit,
    ): Flow<HttpStreamResult> = flow {
        var conn: HttpURLConnection? = null
        try {
            conn = openPostConnection(spec)
            val code = conn.responseCode
            if (code !in 200..299) {
                val errBody = (conn.errorStream ?: conn.inputStream)
                    ?.use { it.bufferedReader(StandardCharsets.UTF_8).readText() }
                    ?: ""
                val retryAfter = conn.getHeaderField("Retry-After")?.toIntOrNull()
                emit(HttpStreamResult.HttpError(code, errBody, retryAfter))
                return@flow
            }

            val reader = BufferedReader(InputStreamReader(conn.inputStream, StandardCharsets.UTF_8))
            val eventBuffer = StringBuilder()
            while (currentCoroutineContext().isActive) {
                val line = reader.readLine() ?: break
                when {
                    line.startsWith("data:") -> {
                        val payload = line.removePrefix("data:").trimStart()
                        if (payload == "[DONE]") break
                        if (eventBuffer.isNotEmpty()) eventBuffer.append('\n')
                        eventBuffer.append(payload)
                    }
                    line.isEmpty() -> {
                        if (eventBuffer.isNotEmpty()) {
                            onSseDataLine(eventBuffer.toString())
                            eventBuffer.setLength(0)
                        }
                    }
                }
            }
            if (eventBuffer.isNotEmpty() && currentCoroutineContext().isActive) {
                onSseDataLine(eventBuffer.toString())
            }
        } catch (ce: CancellationException) {
            conn?.disconnect()
            throw ce
        } finally {
            conn?.disconnect()
        }
    }.flowOn(Dispatchers.IO)

    private fun openPostConnection(spec: HttpRequestSpec): HttpURLConnection {
        val url = URL(spec.url)
        val conn = (url.openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            doOutput = true
            doInput = true
            useCaches = false
            connectTimeout = spec.timeoutMs.coerceIn(5_000, 60_000)
            readTimeout = spec.timeoutMs.coerceIn(5_000, 120_000)
            setRequestProperty("Content-Type", "application/json; charset=utf-8")
            spec.headers.forEach { (k, v) -> setRequestProperty(k, v) }
        }
        OutputStreamWriter(conn.outputStream, StandardCharsets.UTF_8).use { writer ->
            writer.write(spec.bodyJson)
            writer.flush()
        }
        return conn
    }
}

class GeminiProviderAdapter(
    private val transportConfigProvider: () -> AiTransportConfig,
    private val httpTransport: GeminiHttpTransport = HttpUrlConnectionGeminiTransport(),
) : AiProviderAdapter {

    override val providerId: String = "google-gemini-v1beta"

    override fun supportedModels(): List<AiModelDescriptor> = GeminiModelCatalog.MODELS

    override fun generate(request: AiGatewayRequest): Flow<AiStreamEvent> = flow {
        val transport = transportConfigProvider()
        if (!transport.isConfigured()) {
            throw AiGatewayException(AiGatewayError.Unconfigured())
        }
        val model = GeminiModelCatalog.findById(request.config.modelId)
        val bodyJson = GeminiPayloadCodec.buildGenerateBody(request, model)
        val useStream = request.config.streamingEnabled && model.supportsStreaming
        val spec = buildHttpSpec(transport, model.id, bodyJson, useStream, request.config.timeoutMs.toInt())

        if (!useStream) {
            val result = httpTransport.executeUnary(spec)
            val (code, body) = result.getOrElse { throw mapThrowable(it) }
            if (code !in 200..299) {
                throw AiGatewayException(
                    GeminiPayloadCodec.mapHttpError(code, body, retryAfterSeconds = null, modelId = model.id),
                )
            }
            val parsed = GeminiPayloadCodec.parseResponseJson(body, model.id)
            parsed.error?.let { throw AiGatewayException(it) }
            if (parsed.deltaText.isNotEmpty()) {
                emit(AiStreamEvent.Delta(parsed.deltaText))
            }
            emit(AiStreamEvent.Completed(parsed.deltaText, parsed.finishReason, parsed.usage))
            return@flow
        }

        val accumulated = StringBuilder()
        var lastFinishReason: String? = null
        var lastUsage: AiUsageMetadata? = null

        try {
            kotlinx.coroutines.flow.channelFlow {
                httpTransport.executeSseStream(spec) { dataJson ->
                    val parsed = GeminiPayloadCodec.parseResponseJson(dataJson, model.id)
                    parsed.error?.let { throw AiGatewayException(it) }
                    if (parsed.finishReason != null) lastFinishReason = parsed.finishReason
                    if (parsed.usage != null) lastUsage = parsed.usage
                    if (parsed.deltaText.isNotEmpty()) {
                        accumulated.append(parsed.deltaText)
                        send(AiStreamEvent.Delta(parsed.deltaText))
                    }
                }.collect { errResult ->
                    if (errResult is HttpStreamResult.HttpError) {
                        throw AiGatewayException(
                            GeminiPayloadCodec.mapHttpError(
                                statusCode = errResult.statusCode,
                                rawBody = errResult.body,
                                retryAfterSeconds = errResult.retryAfterSeconds,
                                modelId = model.id,
                            ),
                        )
                    }
                }
            }.collect { delta ->
                emit(delta)
            }
            emit(
                AiStreamEvent.Completed(
                    fullText = accumulated.toString(),
                    finishReason = lastFinishReason,
                    usage = lastUsage,
                ),
            )
        } catch (ce: CancellationException) {
            throw ce
        } catch (gw: AiGatewayException) {
            throw gw
        } catch (t: Throwable) {
            throw mapThrowable(t)
        }
    }.flowOn(Dispatchers.IO)

    private fun buildHttpSpec(
        transport: AiTransportConfig,
        modelId: String,
        bodyJson: String,
        streaming: Boolean,
        timeoutMs: Int,
    ): HttpRequestSpec {
        return when (transport.activeMode) {
            AiProviderType.GEMINI_BACKEND_GATEWAY -> {
                val base = transport.backendBaseUrl.trimEnd('/')
                val path = if (streaming) "/v1/ai/stream" else "/v1/ai/generate"
                val headers = buildMap {
                    put("Accept", if (streaming) "text/event-stream" else "application/json")
                    put("X-Jarvis-Model", modelId)
                    if (transport.backendBearerToken.isNotBlank()) {
                        put("Authorization", "Bearer ${transport.backendBearerToken.trim()}")
                    }
                }
                HttpRequestSpec(
                    url = "$base$path",
                    headers = headers,
                    bodyJson = bodyJson,
                    timeoutMs = timeoutMs,
                )
            }
            AiProviderType.GEMINI_DIRECT_DEV -> {
                val base = transport.directEndpointBaseUrl.trimEnd('/')
                val method = if (streaming) "streamGenerateContent?alt=sse" else "generateContent"
                HttpRequestSpec(
                    url = "$base/v1beta/models/$modelId:$method",
                    headers = mapOf(
                        "Accept" to if (streaming) "text/event-stream" else "application/json",
                        "x-goog-api-key" to transport.localDevApiKey.trim(),
                    ),
                    bodyJson = bodyJson,
                    timeoutMs = timeoutMs,
                )
            }
        }
    }

    private fun mapThrowable(t: Throwable): AiGatewayException {
        val err = when (t) {
            is AiGatewayException -> return t
            is SocketTimeoutException -> AiGatewayError.Timeout()
            is IOException -> AiGatewayError.NetworkFailure(
                userMessage = "Network request failed: ${t.message ?: "I/O error"}",
            )
            else -> AiGatewayError.ProviderFailure(userMessage = t.message ?: "Unexpected transport error")
        }
        return AiGatewayException(err, t)
    }
}
