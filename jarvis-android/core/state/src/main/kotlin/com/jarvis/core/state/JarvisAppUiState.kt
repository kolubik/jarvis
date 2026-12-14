package com.jarvis.core.state

import com.jarvis.core.ai.ModelManagerState
import com.jarvis.core.domain.ActivityEvent
import com.jarvis.core.domain.ActivityKind
import com.jarvis.core.domain.AndroidToolCapability
import com.jarvis.core.domain.AssistantMessage
import com.jarvis.core.domain.AudioEnvelope
import com.jarvis.core.domain.AutomationRule
import com.jarvis.core.domain.ConfirmationPrompt
import com.jarvis.core.domain.ContentLoadState
import com.jarvis.core.domain.CoreState
import com.jarvis.core.domain.JarvisDestination
import com.jarvis.core.domain.JarvisSettings
import com.jarvis.core.domain.MemoryCategory
import com.jarvis.core.domain.MemoryEntry
import com.jarvis.core.domain.SystemTelemetrySnapshot
import com.jarvis.core.voice.VoiceUiTelemetry

data class JarvisAppUiState(
    val currentDestination: JarvisDestination = JarvisDestination.HOME,
    val coreState: CoreState = CoreState.IDLE,
    val audioEnvelope: AudioEnvelope = AudioEnvelope.SILENT,
    val telemetry: SystemTelemetrySnapshot = SystemTelemetrySnapshot(),
    val settings: JarvisSettings = JarvisSettings(),
    val systemReducedMotion: Boolean = false,
    val thermalThrottled: Boolean = false,
    val activeConfirmation: ConfirmationPrompt? = null,
    val messages: List<AssistantMessage> = emptyList(),
    val isAiGenerating: Boolean = false,
    val lastFailedPrompt: String? = null,
    val aiErrorMessage: String? = null,
    val modelManagerState: ModelManagerState = ModelManagerState(),
    val contextMaxTurns: Int = 12,
    val voiceTelemetry: VoiceUiTelemetry = VoiceUiTelemetry(),
    val voicePermissionRationaleVisible: Boolean = false,
    val memoryEntries: List<MemoryEntry> = emptyList(),
    val memoryCategoryFilter: MemoryCategory = MemoryCategory.ALL,
    val memorySearchQuery: String = "",
    val memoryLoadState: ContentLoadState = ContentLoadState.READY,
    val tools: List<AndroidToolCapability> = emptyList(),
    val automationRules: List<AutomationRule> = emptyList(),
    val selectedAutomationRuleId: String? = null,
    val activityEvents: List<ActivityEvent> = emptyList(),
    val activityFilter: ActivityKind? = null,
    val quickPromptSheetOpen: Boolean = false,
    val simulationCycleRunning: Boolean = false,
) {
    val effectiveReducedMotion: Boolean
        get() = settings.reducedMotion || systemReducedMotion

    val filteredMemoryEntries: List<MemoryEntry>
        get() = memoryEntries.filter { entry ->
            val categoryMatch = memoryCategoryFilter == MemoryCategory.ALL || entry.category == memoryCategoryFilter
            val query = memorySearchQuery.trim()
            val queryMatch = query.isEmpty() ||
                entry.title.contains(query, ignoreCase = true) ||
                entry.detail.contains(query, ignoreCase = true)
            categoryMatch && queryMatch
        }

    val filteredActivityEvents: List<ActivityEvent>
        get() = if (activityFilter == null) {
            activityEvents
        } else {
            activityEvents.filter { it.kind == activityFilter }
        }

    val selectedAutomationRule: AutomationRule?
        get() = automationRules.firstOrNull { it.id == selectedAutomationRuleId }
}
