package com.jarvis.core.ai

data class MemoryContextSnippet(
    val title: String,
    val content: String,
)

/**
 * Future hook for Phase 2+ encrypted local semantic memory integration.
 */
interface LongTermMemoryProvider {
    suspend fun recallRelevantContext(query: String, limit: Int = 3): List<MemoryContextSnippet>
}

object NoOpLongTermMemoryProvider : LongTermMemoryProvider {
    override suspend fun recallRelevantContext(query: String, limit: Int): List<MemoryContextSnippet> = emptyList()
}

data class ConversationContextConfig(
    val maxTurns: Int = 12,
    val maxContextChars: Int = 16_000,
    val baseSystemInstruction: String = DEFAULT_SYSTEM_INSTRUCTION,
) {
    companion object {
        const val DEFAULT_SYSTEM_INSTRUCTION =
            "You are J.A.R.V.I.S., a concise, technically precise personal AI engineering assistant on Android. " +
                "Provide direct, accurate answers. Never fabricate device actions or claim permissions that were not executed."
    }
}

class ConversationContextManager(
    initialConfig: ConversationContextConfig = ConversationContextConfig(),
    private val memoryProvider: LongTermMemoryProvider = NoOpLongTermMemoryProvider,
) {
    private var config: ConversationContextConfig = initialConfig
    private val history = ArrayList<AiConversationMessage>()

    @Synchronized
    fun updateLimits(maxTurns: Int, maxContextChars: Int = config.maxContextChars) {
        config = config.copy(
            maxTurns = maxTurns.coerceIn(2, 40),
            maxContextChars = maxContextChars.coerceIn(1_000, 64_000),
        )
        trimToBudgetLocked()
    }

    @Synchronized
    fun currentConfig(): ConversationContextConfig = config

    @Synchronized
    fun appendUserMessage(rawText: String): AiConversationMessage {
        val clean = sanitizeSecrets(rawText.trim())
        val msg = AiConversationMessage(role = AiMessageRole.USER, text = clean)
        history.add(msg)
        trimToBudgetLocked()
        return msg
    }

    @Synchronized
    fun appendModelMessage(rawText: String): AiConversationMessage {
        val clean = sanitizeSecrets(rawText.trim())
        val msg = AiConversationMessage(role = AiMessageRole.MODEL, text = clean)
        history.add(msg)
        trimToBudgetLocked()
        return msg
    }

    @Synchronized
    fun replaceLastOrAppendModel(rawText: String) {
        val clean = sanitizeSecrets(rawText.trim())
        if (clean.isEmpty()) return
        history.add(AiConversationMessage(role = AiMessageRole.MODEL, text = clean))
        trimToBudgetLocked()
    }

    @Synchronized
    fun clear() {
        history.clear()
    }

    @Synchronized
    fun snapshot(): List<AiConversationMessage> = history.toList()

    @Synchronized
    fun turnCount(): Int = history.size

    suspend fun buildSystemInstruction(latestQuery: String): String {
        val snippets = runCatching {
            memoryProvider.recallRelevantContext(sanitizeSecrets(latestQuery), limit = 3)
        }.getOrDefault(emptyList())

        val base = synchronized(this) { config.baseSystemInstruction }
        if (snippets.isEmpty()) return base

        val memoryBlock = snippets.joinToString(separator = "\n") { snippet ->
            "- ${sanitizeSecrets(snippet.title)}: ${sanitizeSecrets(snippet.content)}"
        }
        return "$base\n\nRelevant user context:\n$memoryBlock"
    }

    @Synchronized
    fun buildMessagesForRequest(pendingUserMessage: String): List<AiConversationMessage> {
        val sanitizedPending = sanitizeSecrets(pendingUserMessage.trim())
        val combined = ArrayList<AiConversationMessage>(history.size + 1)
        combined.addAll(history)
        combined.add(AiConversationMessage(role = AiMessageRole.USER, text = sanitizedPending))
        return applyWindowLimits(combined, config.maxTurns, config.maxContextChars)
    }

    private fun trimToBudgetLocked() {
        val trimmed = applyWindowLimits(history, config.maxTurns, config.maxContextChars)
        history.clear()
        history.addAll(trimmed)
    }

    companion object {
        private val googleKeyRegex = Regex("""AIza[0-9A-Za-z\-_]{20,}""")
        private val bearerRegex = Regex("""(?i)(Bearer\s+)[A-Za-z0-9\-._~+/]+=*""")
        private val headerKeyRegex = Regex("""(?i)(x-goog-api-key\s*[:=]\s*)\S+""")

        fun sanitizeSecrets(input: String): String {
            if (input.isEmpty()) return input
            var out = googleKeyRegex.replace(input, "[REDACTED_KEY]")
            out = bearerRegex.replace(out, "$1[REDACTED_TOKEN]")
            out = headerKeyRegex.replace(out, "$1[REDACTED_KEY]")
            return out
        }

        internal fun applyWindowLimits(
            messages: List<AiConversationMessage>,
            maxTurns: Int,
            maxContextChars: Int,
        ): List<AiConversationMessage> {
            if (messages.isEmpty()) return emptyList()
            val boundedByCount = if (messages.size > maxTurns) {
                messages.takeLast(maxTurns)
            } else {
                messages.toMutableList()
            }

            // Drop oldest turns first until total character budget fits, always keeping the newest message.
            val result = boundedByCount.toMutableList()
            var totalChars = result.sumOf { it.text.length }
            while (result.size > 1 && totalChars > maxContextChars) {
                val removed = result.removeAt(0)
                totalChars -= removed.text.length
            }

            // If single remaining message still exceeds char budget, cap from the tail safely.
            if (result.size == 1 && result[0].text.length > maxContextChars) {
                val single = result[0]
                result[0] = single.copy(text = single.text.takeLast(maxContextChars))
            }

            // Gemini expects conversation history to start with a USER turn when possible.
            while (result.size > 1 && result.first().role != AiMessageRole.USER) {
                result.removeAt(0)
            }

            return result
        }
    }
}
