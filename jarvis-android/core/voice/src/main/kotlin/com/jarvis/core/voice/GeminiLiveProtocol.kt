package com.jarvis.core.voice

import com.jarvis.core.ai.ConversationContextManager
import org.json.JSONArray
import org.json.JSONObject

data class LiveFunctionDeclaration(
    val name: String,
    val description: String,
    val nonBlocking: Boolean = true,
)

data class LiveToolCall(
    val id: String,
    val name: String,
    val argsJson: String,
)

sealed interface GeminiLiveServerEvent {
    data object SetupComplete : GeminiLiveServerEvent
    data class AudioChunk(val pcm16LeBytes: ByteArray, val sampleRateHz: Int) : GeminiLiveServerEvent
    data class InputTranscript(val text: String, val isInterim: Boolean) : GeminiLiveServerEvent
    data class OutputTranscript(val text: String) : GeminiLiveServerEvent
    data class ModelTextChunk(val text: String) : GeminiLiveServerEvent
    data object Interrupted : GeminiLiveServerEvent
    data object TurnComplete : GeminiLiveServerEvent
    data class InteractionStatusChanged(val status: String) : GeminiLiveServerEvent
    data class ToolCallRequested(val calls: List<LiveToolCall>) : GeminiLiveServerEvent
    data class SessionResumptionUpdated(val newHandle: String, val resumable: Boolean) : GeminiLiveServerEvent
    data class GoAwayReceived(val timeLeft: String?) : GeminiLiveServerEvent
    data class ErrorEvent(val error: VoiceError) : GeminiLiveServerEvent
}

/**
 * Official Gemini Live v1beta BidiGenerateContent JSON wire protocol codec.
 * Supports setup, realtimeInput.audio, activityStart/End, toolResponse,
 * serverContent, transcriptions, interruptions, goAway, and sessionResumptionUpdate.
 */
object GeminiLiveProtocol {

    fun buildSetupJson(
        config: LiveSessionConfig,
        resumptionHandle: String? = null,
        tools: List<LiveFunctionDeclaration> = emptyList(),
    ): String {
        val modelSpec = GeminiLiveCatalog.findModel(config.modelId)
        val genConfig = JSONObject()
            .put("responseModalities", JSONArray().put("AUDIO"))
            .put(
                "speechConfig",
                JSONObject().put(
                    "voiceConfig",
                    JSONObject().put(
                        "prebuiltVoiceConfig",
                        JSONObject().put("voiceName", config.voiceName.ifBlank { GeminiLiveCatalog.DEFAULT_VOICE_NAME }),
                    ),
                ),
            )

        if (modelSpec.supportsThinking && config.thinkingLevel in modelSpec.supportedThinkingLevels) {
            genConfig.put(
                "thinkingConfig",
                JSONObject().put("thinkingLevel", config.thinkingLevel.wireValue),
            )
        }

        val setupObj = JSONObject()
            .put("model", "models/${modelSpec.id}")
            .put("generationConfig", genConfig)

        if (config.systemInstruction.isNotBlank()) {
            setupObj.put(
                "systemInstruction",
                JSONObject().put(
                    "parts",
                    JSONArray().put(
                        JSONObject().put("text", ConversationContextManager.sanitizeSecrets(config.systemInstruction)),
                    ),
                ),
            )
        }

        if (config.enableInputTranscription) {
            setupObj.put("inputAudioTranscription", JSONObject())
        }
        if (config.enableOutputTranscription) {
            setupObj.put("outputAudioTranscription", JSONObject())
        }

        // Continuous conversation uses automatic server VAD; Push-to-Talk uses explicit activityStart/activityEnd.
        setupObj.put(
            "realtimeInputConfig",
            JSONObject().put(
                "automaticActivityDetection",
                JSONObject().put("disabled", !config.continuousMode),
            ),
        )

        if (!resumptionHandle.isNullOrBlank()) {
            setupObj.put(
                "sessionResumption",
                JSONObject().put("handle", resumptionHandle),
            )
        } else {
            setupObj.put("sessionResumption", JSONObject())
        }

        if (tools.isNotEmpty()) {
            val decls = JSONArray()
            for (tool in tools) {
                val obj = JSONObject()
                    .put("name", tool.name)
                    .put("description", tool.description)
                // Per Gemini Live specification: non-MINIMAL thinking modes require NON_BLOCKING behavior
                if (tool.nonBlocking || config.thinkingLevel != LiveThinkingLevel.MINIMAL) {
                    obj.put("behavior", "NON_BLOCKING")
                }
                decls.put(obj)
            }
            setupObj.put("tools", JSONArray().put(JSONObject().put("functionDeclarations", decls)))
        }

        return JSONObject().put("setup", setupObj).toString()
    }

    fun buildRealtimeAudioJson(pcm16kMonoBytes: ByteArray): String {
        val base64Audio = PcmAudioConverter.encodeBase64(pcm16kMonoBytes)
        return JSONObject().put(
            "realtimeInput",
            JSONObject().put(
                "audio",
                JSONObject()
                    .put("mimeType", "audio/pcm;rate=16000")
                    .put("data", base64Audio),
            ),
        ).toString()
    }

    fun buildActivityStartJson(): String =
        JSONObject().put(
            "realtimeInput",
            JSONObject().put("activityStart", JSONObject()),
        ).toString()

    fun buildActivityEndJson(): String =
        JSONObject().put(
            "realtimeInput",
            JSONObject().put("activityEnd", JSONObject()),
        ).toString()

    fun buildAudioStreamEndJson(): String =
        JSONObject().put(
            "realtimeInput",
            JSONObject().put("audioStreamEnd", true),
        ).toString()

    fun buildTextTurnJson(text: String): String =
        JSONObject().put(
            "realtimeInput",
            JSONObject().put("text", ConversationContextManager.sanitizeSecrets(text)),
        ).toString()

    fun buildToolResponseJson(
        callId: String,
        name: String,
        resultPayload: JSONObject,
    ): String {
        val fnResponse = JSONObject()
            .put("id", callId)
            .put("name", name)
            .put("response", resultPayload)
        return JSONObject().put(
            "toolResponse",
            JSONObject().put("functionResponses", JSONArray().put(fnResponse)),
        ).toString()
    }

    fun parseServerMessage(rawJson: String): List<GeminiLiveServerEvent> {
        val trimmed = rawJson.trim()
        if (trimmed.isEmpty()) return emptyList()

        val root = runCatching { JSONObject(trimmed) }.getOrElse {
            return listOf(
                GeminiLiveServerEvent.ErrorEvent(
                    VoiceError.ProtocolError(userMessage = "Malformed frame from Gemini Live."),
                ),
            )
        }

        val events = mutableListOf<GeminiLiveServerEvent>()

        if (root.has("error")) {
            val errObj = root.optJSONObject("error")
            val code = errObj?.optInt("code", 0)?.takeIf { it > 0 }
            val msg = errObj?.optString("message")?.takeIf { it.isNotBlank() }
                ?.let { ConversationContextManager.sanitizeSecrets(it) }
                ?: "Gemini Live returned a protocol error."
            val mapped = when (code) {
                401, 403 -> VoiceError.AuthenticationFailed(msg)
                else -> VoiceError.ProtocolError(code = code, userMessage = msg)
            }
            events += GeminiLiveServerEvent.ErrorEvent(mapped)
            return events
        }

        if (root.has("setupComplete")) {
            events += GeminiLiveServerEvent.SetupComplete
        }

        root.optJSONObject("sessionResumptionUpdate")?.let { sru ->
            val handle = sru.optString("newHandle")
            val resumable = sru.optBoolean("resumable", handle.isNotBlank())
            if (handle.isNotBlank()) {
                events += GeminiLiveServerEvent.SessionResumptionUpdated(handle, resumable)
            }
        }

        root.optJSONObject("goAway")?.let { goAway ->
            val timeLeft = goAway.optString("timeLeft").takeIf { it.isNotBlank() }
            events += GeminiLiveServerEvent.GoAwayReceived(timeLeft)
        }

        root.optJSONObject("toolCall")?.let { tc ->
            val fnCalls = tc.optJSONArray("functionCalls")
            if (fnCalls != null && fnCalls.length() > 0) {
                val parsed = buildList {
                    for (i in 0 until fnCalls.length()) {
                        val obj = fnCalls.optJSONObject(i) ?: continue
                        val id = obj.optString("id")
                        val name = obj.optString("name")
                        if (name.isNotBlank()) {
                            add(
                                LiveToolCall(
                                    id = id,
                                    name = name,
                                    argsJson = obj.optJSONObject("args")?.toString() ?: "{}",
                                ),
                            )
                        }
                    }
                }
                if (parsed.isNotEmpty()) {
                    events += GeminiLiveServerEvent.ToolCallRequested(parsed)
                }
            }
        }

        root.optJSONObject("serverContent")?.let { sc ->
            if (sc.optBoolean("interrupted", false)) {
                events += GeminiLiveServerEvent.Interrupted
            }

            sc.optJSONObject("interimInputTranscription")?.optString("text")
                ?.takeIf { it.isNotEmpty() }
                ?.let { events += GeminiLiveServerEvent.InputTranscript(it, isInterim = true) }

            sc.optJSONObject("inputTranscription")?.optString("text")
                ?.takeIf { it.isNotEmpty() }
                ?.let { events += GeminiLiveServerEvent.InputTranscript(it, isInterim = false) }

            sc.optJSONObject("outputTranscription")?.optString("text")
                ?.takeIf { it.isNotEmpty() }
                ?.let { events += GeminiLiveServerEvent.OutputTranscript(it) }

            sc.optJSONObject("modelTurn")?.optJSONArray("parts")?.let { parts ->
                for (i in 0 until parts.length()) {
                    val part = parts.optJSONObject(i) ?: continue
                    if (part.optBoolean("thought", false)) continue

                    part.optJSONObject("inlineData")?.let { inline ->
                        val mimeType = inline.optString("mimeType")
                        val data = inline.optString("data")
                        if (data.isNotEmpty() && (mimeType.isBlank() || mimeType.startsWith("audio/", ignoreCase = true))) {
                            val pcm = runCatching { PcmAudioConverter.decodeBase64(data) }.getOrNull()
                            if (pcm != null && pcm.isNotEmpty()) {
                                val rate = PcmAudioConverter.parseSampleRateFromMimeType(mimeType, defaultRateHz = 24_000)
                                events += GeminiLiveServerEvent.AudioChunk(pcm, rate)
                            }
                        }
                    }

                    part.optString("text").takeIf { it.isNotEmpty() }?.let { text ->
                        events += GeminiLiveServerEvent.ModelTextChunk(text)
                    }
                }
            }

            val interactionStatus = sc.optString("interactionStatus").takeIf { it.isNotBlank() }
            if (interactionStatus != null) {
                events += GeminiLiveServerEvent.InteractionStatusChanged(interactionStatus)
            }

            if (sc.optBoolean("turnComplete", false)) {
                events += GeminiLiveServerEvent.TurnComplete
            }
        }

        return events
    }
}
