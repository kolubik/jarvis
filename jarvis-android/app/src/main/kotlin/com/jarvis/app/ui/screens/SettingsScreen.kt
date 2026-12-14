package com.jarvis.app.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.jarvis.core.ai.ProviderConnectionStatus
import com.jarvis.core.ai.ThinkingLevelOption
import com.jarvis.core.designsystem.JarvisOutlinedButton
import com.jarvis.core.designsystem.JarvisPalette
import com.jarvis.core.designsystem.JarvisSectionHeader
import com.jarvis.core.designsystem.JarvisSpacing
import com.jarvis.core.designsystem.JarvisSurfaceCard
import com.jarvis.core.designsystem.JarvisTheme
import com.jarvis.core.domain.CoreState
import com.jarvis.core.domain.QualityTier
import com.jarvis.core.domain.VoiceInputMode
import com.jarvis.core.state.JarvisAppUiState
import com.jarvis.core.voice.GeminiLiveCatalog
import com.jarvis.core.voice.LiveThinkingLevel

@Composable
fun SettingsScreen(
    uiState: JarvisAppUiState,
    onSelectAiModel: (String) -> Unit,
    onSelectThinkingLevel: (ThinkingLevelOption) -> Unit,
    onStreamingEnabledChange: (Boolean) -> Unit,
    onTimeoutSecondsChange: (Int) -> Unit,
    onContextMaxTurnsChange: (Int) -> Unit,
    onSelectLiveVoiceName: (String) -> Unit,
    onSelectLiveThinkingLevel: (LiveThinkingLevel) -> Unit,
    onQualityTierChange: (QualityTier) -> Unit,
    onReducedMotionChange: (Boolean) -> Unit,
    onAudioReactivityChange: (Float) -> Unit,
    onVoiceModeChange: (VoiceInputMode) -> Unit,
    onPrivacyModeChange: (Boolean) -> Unit,
    onHighContrastChange: (Boolean) -> Unit,
    onToggleOffline: () -> Unit,
    onTriggerError: () -> Unit,
    onClearFault: () -> Unit,
    onToggleDemoCycle: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val modelState = uiState.modelManagerState
    val statusAccent = when (modelState.connectionStatus) {
        ProviderConnectionStatus.READY -> JarvisTheme.extended.emeraldAccent
        ProviderConnectionStatus.CONNECTING,
        ProviderConnectionStatus.STREAMING -> JarvisTheme.extended.cyanAccent
        ProviderConnectionStatus.UNCONFIGURED -> JarvisTheme.extended.warningAccent
        ProviderConnectionStatus.OFFLINE -> JarvisTheme.extended.offlineMuted
        ProviderConnectionStatus.ERROR -> JarvisTheme.extended.errorAccent
    }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = JarvisSpacing.md),
        contentPadding = PaddingValues(vertical = JarvisSpacing.sm),
        verticalArrangement = Arrangement.spacedBy(JarvisSpacing.md),
    ) {
        item {
            JarvisSectionHeader(
                title = "System & AI Core Settings",
                subtitle = "Manages Gemini model selection, Filament 3D rendering, accessibility, and diagnostics",
            )
        }

        // Section 1: Gemini AI Gateway & Model Manager (No API Key UI)
        item {
            JarvisSurfaceCard(
                modifier = Modifier.fillMaxWidth(),
                borderColor = statusAccent.copy(alpha = 0.45f),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "GEMINI AI CORE & MODEL MANAGER",
                        style = MaterialTheme.typography.labelMedium,
                        color = JarvisTheme.extended.cyanAccent,
                    )
                    Text(
                        text = modelState.connectionStatus.label.uppercase(),
                        style = MaterialTheme.typography.labelSmall,
                        color = statusAccent,
                    )
                }

                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = modelState.transportSummary.ifBlank { modelState.transportMode.displayName },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )

                modelState.lastError?.let { gatewayError ->
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "Last gateway error: ${gatewayError.userMessage}",
                        style = MaterialTheme.typography.bodySmall,
                        color = JarvisTheme.extended.errorAccent,
                    )
                }

                Spacer(modifier = Modifier.height(12.dp))
                Text(
                    text = "ACTIVE GEMINI MODEL",
                    style = MaterialTheme.typography.labelSmall,
                    color = JarvisTheme.extended.textMuted,
                )
                Spacer(modifier = Modifier.height(6.dp))

                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    modelState.availableModels.forEach { model ->
                        val selected = model.id == modelState.selectedModel.id
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = if (selected) JarvisTheme.extended.cyanAccent.copy(alpha = 0.16f) else JarvisPalette.VoidBlack,
                            border = BorderStroke(
                                JarvisSpacing.hairline,
                                if (selected) JarvisTheme.extended.cyanAccent else JarvisTheme.extended.borderHairline,
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onSelectAiModel(model.id) },
                        ) {
                            Column(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalArrangement = Arrangement.spacedBy(2.dp),
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(
                                        text = model.displayName,
                                        style = MaterialTheme.typography.titleSmall,
                                        color = if (selected) JarvisTheme.extended.cyanAccent else MaterialTheme.colorScheme.onSurface,
                                    )
                                    Text(
                                        text = model.tierLabel,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = JarvisTheme.extended.textMuted,
                                    )
                                }
                                Text(
                                    text = model.notes,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))
                Text(
                    text = "THINKING LEVEL (${modelState.selectedModel.displayName.uppercase()})",
                    style = MaterialTheme.typography.labelSmall,
                    color = JarvisTheme.extended.textMuted,
                )
                Spacer(modifier = Modifier.height(6.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    modelState.selectedModel.supportedThinkingLevels.forEach { level ->
                        val selected = modelState.generationConfig.thinkingLevel == level
                        Surface(
                            modifier = Modifier
                                .weight(1f)
                                .clickable { onSelectThinkingLevel(level) },
                            shape = RoundedCornerShape(8.dp),
                            color = if (selected) JarvisTheme.extended.emeraldAccent.copy(alpha = 0.16f) else JarvisPalette.VoidBlack,
                            border = BorderStroke(
                                JarvisSpacing.hairline,
                                if (selected) JarvisTheme.extended.emeraldAccent else JarvisTheme.extended.borderHairline,
                            ),
                        ) {
                            Text(
                                text = level.label,
                                style = MaterialTheme.typography.labelSmall,
                                color = if (selected) JarvisTheme.extended.emeraldAccent else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 8.dp),
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))
                SettingSwitchRow(
                    title = "SSE Response Streaming",
                    subtitle = "Stream tokens incrementally over streamGenerateContent",
                    checked = modelState.generationConfig.streamingEnabled,
                    onCheckedChange = onStreamingEnabledChange,
                )

                Spacer(modifier = Modifier.height(10.dp))
                Text(
                    text = "CONVERSATION CONTEXT WINDOW (${uiState.contextMaxTurns} TURNS)",
                    style = MaterialTheme.typography.labelSmall,
                    color = JarvisTheme.extended.textMuted,
                )
                Spacer(modifier = Modifier.height(6.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    listOf(6, 12, 20).forEach { turnLimit ->
                        val selected = uiState.contextMaxTurns == turnLimit
                        Surface(
                            modifier = Modifier
                                .weight(1f)
                                .clickable { onContextMaxTurnsChange(turnLimit) },
                            shape = RoundedCornerShape(8.dp),
                            color = if (selected) JarvisTheme.extended.cyanAccent.copy(alpha = 0.16f) else JarvisPalette.VoidBlack,
                            border = BorderStroke(
                                JarvisSpacing.hairline,
                                if (selected) JarvisTheme.extended.cyanAccent else JarvisTheme.extended.borderHairline,
                            ),
                        ) {
                            Text(
                                text = "$turnLimit Turns",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (selected) JarvisTheme.extended.cyanAccent else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 8.dp),
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))
                val activeTimeoutSec = (modelState.generationConfig.timeoutMs / 1_000L).toInt()
                Text(
                    text = "REQUEST TIMEOUT (${activeTimeoutSec}s)",
                    style = MaterialTheme.typography.labelSmall,
                    color = JarvisTheme.extended.textMuted,
                )
                Spacer(modifier = Modifier.height(6.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    listOf(15, 30, 60).forEach { timeoutSec ->
                        val selected = activeTimeoutSec == timeoutSec
                        Surface(
                            modifier = Modifier
                                .weight(1f)
                                .clickable { onTimeoutSecondsChange(timeoutSec) },
                            shape = RoundedCornerShape(8.dp),
                            color = if (selected) JarvisTheme.extended.cyanAccent.copy(alpha = 0.16f) else JarvisPalette.VoidBlack,
                            border = BorderStroke(
                                JarvisSpacing.hairline,
                                if (selected) JarvisTheme.extended.cyanAccent else JarvisTheme.extended.borderHairline,
                            ),
                        ) {
                            Text(
                                text = "${timeoutSec}s",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (selected) JarvisTheme.extended.cyanAccent else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 8.dp),
                            )
                        }
                    }
                }
            }
        }

        // Section 2: Neural Core 3D Engine
        item {
            JarvisSurfaceCard(modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = "NEURAL CORE 3D QUALITY",
                    style = MaterialTheme.typography.labelMedium,
                    color = JarvisTheme.extended.cyanAccent,
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = if (uiState.thermalThrottled) {
                        "Thermal pressure detected — AUTO tier stepping down safely"
                    } else {
                        "Select Filament LOD, bloom, and dynamic resolution preset"
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (uiState.thermalThrottled) {
                        JarvisTheme.extended.warningAccent
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                )
                Spacer(modifier = Modifier.height(10.dp))

                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    QualityTier.entries.forEach { tier ->
                        val selected = uiState.settings.qualityTier == tier
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = if (selected) JarvisTheme.extended.cyanAccent.copy(alpha = 0.16f) else JarvisPalette.VoidBlack,
                            border = BorderStroke(
                                JarvisSpacing.hairline,
                                if (selected) JarvisTheme.extended.cyanAccent else JarvisTheme.extended.borderHairline,
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onQualityTierChange(tier) },
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = tier.displayName,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = if (selected) JarvisTheme.extended.cyanAccent else MaterialTheme.colorScheme.onSurface,
                                )
                                Text(
                                    text = "${tier.targetFps} FPS TARGET",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = JarvisTheme.extended.textMuted,
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Reduced Motion",
                            style = MaterialTheme.typography.titleMedium,
                        )
                        Text(
                            text = if (uiState.systemReducedMotion) {
                                "Active via Android System Animator Scale = 0"
                            } else {
                                "Damps orbital spin and disables rapid vertex turbulence"
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Switch(
                        checked = uiState.settings.reducedMotion || uiState.systemReducedMotion,
                        onCheckedChange = onReducedMotionChange,
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = JarvisPalette.VoidBlack,
                            checkedTrackColor = JarvisTheme.extended.cyanAccent,
                        ),
                    )
                }

                Spacer(modifier = Modifier.height(12.dp))
                Text(
                    text = "AUDIO REACTIVITY (${(uiState.settings.audioReactivity * 100).toInt()}%)",
                    style = MaterialTheme.typography.labelSmall,
                    color = JarvisTheme.extended.emeraldAccent,
                )
                Slider(
                    value = uiState.settings.audioReactivity,
                    onValueChange = onAudioReactivityChange,
                    valueRange = 0f..1.5f,
                    colors = SliderDefaults.colors(
                        thumbColor = JarvisTheme.extended.emeraldAccent,
                        activeTrackColor = JarvisTheme.extended.emeraldAccent,
                    ),
                )
            }
        }

        // Section 3: Voice, Privacy, HUD Contrast
        item {
            JarvisSurfaceCard(modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = "VOICE, PRIVACY & ACCESSIBILITY",
                    style = MaterialTheme.typography.labelMedium,
                    color = JarvisTheme.extended.emeraldAccent,
                )
                Spacer(modifier = Modifier.height(10.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    VoiceInputMode.entries.forEach { mode ->
                        val selected = uiState.settings.voiceMode == mode
                        Surface(
                            modifier = Modifier
                                .weight(1f)
                                .clickable { onVoiceModeChange(mode) },
                            shape = RoundedCornerShape(8.dp),
                            color = if (selected) JarvisTheme.extended.emeraldAccent.copy(alpha = 0.16f) else JarvisPalette.VoidBlack,
                            border = BorderStroke(
                                JarvisSpacing.hairline,
                                if (selected) JarvisTheme.extended.emeraldAccent else JarvisTheme.extended.borderHairline,
                            ),
                        ) {
                            Text(
                                text = mode.label,
                                style = MaterialTheme.typography.labelSmall,
                                color = if (selected) JarvisTheme.extended.emeraldAccent else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(10.dp),
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))
                val voiceState = uiState.voiceTelemetry
                Text(
                    text = "GEMINI LIVE VOICE (${voiceState.modelId.uppercase()} • ${voiceState.sessionState.label.uppercase()})",
                    style = MaterialTheme.typography.labelSmall,
                    color = JarvisTheme.extended.cyanAccent,
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = voiceState.authSummary.ifBlank { voiceState.authMode.displayName },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = "PRESET VOICE",
                    style = MaterialTheme.typography.labelSmall,
                    color = JarvisTheme.extended.textMuted,
                )
                Spacer(modifier = Modifier.height(6.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    GeminiLiveCatalog.PRESET_VOICES.take(3).forEach { voice ->
                        val selected = voiceState.voiceName == voice
                        Surface(
                            modifier = Modifier
                                .weight(1f)
                                .clickable { onSelectLiveVoiceName(voice) },
                            shape = RoundedCornerShape(8.dp),
                            color = if (selected) JarvisTheme.extended.cyanAccent.copy(alpha = 0.16f) else JarvisPalette.VoidBlack,
                            border = BorderStroke(
                                JarvisSpacing.hairline,
                                if (selected) JarvisTheme.extended.cyanAccent else JarvisTheme.extended.borderHairline,
                            ),
                        ) {
                            Text(
                                text = voice,
                                style = MaterialTheme.typography.labelSmall,
                                color = if (selected) JarvisTheme.extended.cyanAccent else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 8.dp),
                            )
                        }
                    }
                }
                Spacer(modifier = Modifier.height(6.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    GeminiLiveCatalog.PRESET_VOICES.drop(3).forEach { voice ->
                        val selected = voiceState.voiceName == voice
                        Surface(
                            modifier = Modifier
                                .weight(1f)
                                .clickable { onSelectLiveVoiceName(voice) },
                            shape = RoundedCornerShape(8.dp),
                            color = if (selected) JarvisTheme.extended.cyanAccent.copy(alpha = 0.16f) else JarvisPalette.VoidBlack,
                            border = BorderStroke(
                                JarvisSpacing.hairline,
                                if (selected) JarvisTheme.extended.cyanAccent else JarvisTheme.extended.borderHairline,
                            ),
                        ) {
                            Text(
                                text = voice,
                                style = MaterialTheme.typography.labelSmall,
                                color = if (selected) JarvisTheme.extended.cyanAccent else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 8.dp),
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))
                Text(
                    text = "LIVE THINKING LEVEL",
                    style = MaterialTheme.typography.labelSmall,
                    color = JarvisTheme.extended.textMuted,
                )
                Spacer(modifier = Modifier.height(6.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    LiveThinkingLevel.entries.forEach { level ->
                        val selected = voiceState.thinkingLevel == level
                        Surface(
                            modifier = Modifier
                                .weight(1f)
                                .clickable { onSelectLiveThinkingLevel(level) },
                            shape = RoundedCornerShape(8.dp),
                            color = if (selected) JarvisTheme.extended.emeraldAccent.copy(alpha = 0.16f) else JarvisPalette.VoidBlack,
                            border = BorderStroke(
                                JarvisSpacing.hairline,
                                if (selected) JarvisTheme.extended.emeraldAccent else JarvisTheme.extended.borderHairline,
                            ),
                        ) {
                            Text(
                                text = level.wireValue,
                                style = MaterialTheme.typography.labelSmall,
                                color = if (selected) JarvisTheme.extended.emeraldAccent else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 8.dp),
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))
                SettingSwitchRow(
                    title = "Privacy Mode",
                    subtitle = "Masks stored memory details across HUD cards",
                    checked = uiState.settings.privacyMode,
                    onCheckedChange = onPrivacyModeChange,
                )

                Spacer(modifier = Modifier.height(8.dp))
                SettingSwitchRow(
                    title = "High-Contrast HUD",
                    subtitle = "Increases border luminance and surface contrast",
                    checked = uiState.settings.highContrastHud,
                    onCheckedChange = onHighContrastChange,
                )
            }
        }

        // Section 4: Fault & State Simulation Controls
        item {
            JarvisSurfaceCard(modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = "FAULT & STATE SIMULATION",
                    style = MaterialTheme.typography.labelMedium,
                    color = JarvisTheme.extended.warningAccent,
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "Verify Neural Core OFFLINE, ERROR, and automated 9-state visual transitions.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(modifier = Modifier.height(10.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    JarvisOutlinedButton(
                        text = if (uiState.coreState == CoreState.OFFLINE) "Restore Online" else "Sim Offline",
                        onClick = onToggleOffline,
                        accentColor = JarvisTheme.extended.offlineMuted,
                        modifier = Modifier.weight(1f),
                    )
                    JarvisOutlinedButton(
                        text = if (uiState.coreState == CoreState.ERROR) "Clear Fault" else "Sim Error",
                        onClick = {
                            if (uiState.coreState == CoreState.ERROR) onClearFault() else onTriggerError()
                        },
                        accentColor = JarvisTheme.extended.errorAccent,
                        modifier = Modifier.weight(1f),
                    )
                }
                Spacer(modifier = Modifier.height(8.dp))
                JarvisOutlinedButton(
                    text = if (uiState.simulationCycleRunning) "Stop 9-State Auto Cycle" else "Run 9-State Showcase Cycle",
                    onClick = onToggleDemoCycle,
                    accentColor = JarvisTheme.extended.cyanAccent,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}

@Composable
private fun SettingSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = JarvisPalette.VoidBlack,
                checkedTrackColor = JarvisTheme.extended.emeraldAccent,
            ),
        )
    }
}
