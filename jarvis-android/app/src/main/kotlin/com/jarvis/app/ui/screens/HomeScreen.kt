package com.jarvis.app.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoMode
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Keyboard
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MicOff
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.jarvis.core.designsystem.JarvisOutlinedButton
import com.jarvis.core.designsystem.JarvisPalette
import com.jarvis.core.designsystem.JarvisPrimaryButton
import com.jarvis.core.designsystem.JarvisSpacing
import com.jarvis.core.designsystem.JarvisStatusIndicator
import com.jarvis.core.designsystem.JarvisTelemetryTile
import com.jarvis.core.designsystem.JarvisSurfaceCard
import com.jarvis.core.designsystem.JarvisTheme
import com.jarvis.core.designsystem.accent
import com.jarvis.core.domain.CoreState
import com.jarvis.core.domain.JarvisDestination
import com.jarvis.core.state.JarvisAppUiState
import com.jarvis.core.voice.VoicePermissionStatus

@Composable
fun HomeScreen(
    uiState: JarvisAppUiState,
    showUtilityShortcuts: Boolean,
    onSelectDestination: (JarvisDestination) -> Unit,
    onSelectState: (CoreState) -> Unit,
    onToggleDemoCycle: () -> Unit,
    onVoiceTrigger: () -> Unit,
    onToggleMute: () -> Unit,
    onOpenQuickPrompt: () -> Unit,
    onRequestMicPermission: () -> Unit,
    onOpenAppSettings: () -> Unit,
    onDismissMicRationale: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val accent = uiState.coreState.accent()

    Box(modifier = modifier.fillMaxSize()) {
        // Subtle top and bottom atmospheric scrims for HUD contrast without blocking the 3D core
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(120.dp)
                .align(Alignment.TopCenter)
                .background(
                    Brush.verticalGradient(
                        listOf(
                            JarvisTheme.extended.voidBackground.copy(alpha = 0.88f),
                            Color.Transparent,
                        ),
                    ),
                ),
        )
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(270.dp)
                .align(Alignment.BottomCenter)
                .background(
                    Brush.verticalGradient(
                        listOf(
                            Color.Transparent,
                            JarvisTheme.extended.voidBackground.copy(alpha = 0.92f),
                            JarvisTheme.extended.voidBackground,
                        ),
                    ),
                ),
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = JarvisSpacing.md, vertical = JarvisSpacing.sm),
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            // Top minimal HUD
            Column(verticalArrangement = Arrangement.spacedBy(JarvisSpacing.xs)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column {
                        Text(
                            text = "J.A.R.V.I.S.",
                            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onBackground,
                        )
                        Text(
                            text = uiState.coreState.statusSubtitle,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        if (showUtilityShortcuts) {
                            IconButton(onClick = { onSelectDestination(JarvisDestination.AUTOMATION) }) {
                                Icon(
                                    imageVector = Icons.Rounded.AutoMode,
                                    contentDescription = "Automation",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            IconButton(onClick = { onSelectDestination(JarvisDestination.ACTIVITY) }) {
                                Icon(
                                    imageVector = Icons.Rounded.History,
                                    contentDescription = "Activity",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                        JarvisStatusIndicator(coreState = uiState.coreState, compact = true)
                    }
                }

                // Drag hint line
                Text(
                    text = "DRAG CORE TO INSPECT 3D GYRO-MATRIX • AUDIO RMS ${(uiState.audioEnvelope.rms * 100).toInt()}%",
                    style = MaterialTheme.typography.labelSmall,
                    color = accent.primary.copy(alpha = 0.78f),
                )
            }

            // Open centerpiece left unobstructed for Filament 3D Neural Core
            Spacer(modifier = Modifier.weight(1f))

            // Bottom telemetry + 9-state test controls + Mic/Text actions
            Column(verticalArrangement = Arrangement.spacedBy(JarvisSpacing.sm)) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(JarvisSpacing.xs),
                ) {
                    JarvisTelemetryTile(
                        label = "System",
                        value = uiState.telemetry.systemHealth,
                        accentColor = accent.primary,
                        modifier = Modifier.width(126.dp),
                    )
                    JarvisTelemetryTile(
                        label = "AI Link",
                        value = uiState.telemetry.aiConnection.label,
                        accentColor = JarvisTheme.extended.cyanAccent,
                        modifier = Modifier.width(156.dp),
                    )
                    JarvisTelemetryTile(
                        label = "Voice",
                        value = uiState.telemetry.voiceStatus,
                        accentColor = JarvisTheme.extended.emeraldAccent,
                        modifier = Modifier.width(148.dp),
                    )
                    JarvisTelemetryTile(
                        label = "Memory",
                        value = uiState.telemetry.memoryStatus,
                        accentColor = JarvisTheme.extended.cyanAccent,
                        modifier = Modifier.width(156.dp),
                    )
                    JarvisTelemetryTile(
                        label = "Security",
                        value = uiState.telemetry.securityStatus,
                        accentColor = JarvisTheme.extended.warningAccent,
                        modifier = Modifier.width(152.dp),
                    )
                }

                // Interactive 9-state selector bar for visual verification
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = if (uiState.simulationCycleRunning) {
                            JarvisTheme.extended.emeraldAccent.copy(alpha = 0.2f)
                        } else {
                            JarvisPalette.ObsidianElevated
                        },
                        border = BorderStroke(
                            JarvisSpacing.hairline,
                            if (uiState.simulationCycleRunning) JarvisTheme.extended.emeraldAccent else JarvisTheme.extended.borderHairline,
                        ),
                        modifier = Modifier.clickable(onClick = onToggleDemoCycle),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Icon(
                                imageVector = if (uiState.simulationCycleRunning) Icons.Rounded.Stop else Icons.Rounded.PlayArrow,
                                contentDescription = null,
                                tint = JarvisTheme.extended.emeraldAccent,
                                modifier = Modifier.size(14.dp),
                            )
                            Text(
                                text = if (uiState.simulationCycleRunning) "STOP CYCLE" else "CYCLE 9",
                                style = MaterialTheme.typography.labelSmall,
                                color = JarvisTheme.extended.emeraldAccent,
                            )
                        }
                    }

                    CoreState.entries.forEach { state ->
                        val selected = state == uiState.coreState
                        val stateColor = state.accent().primary
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = if (selected) stateColor.copy(alpha = 0.22f) else JarvisPalette.ObsidianSurface.copy(alpha = 0.85f),
                            border = BorderStroke(
                                JarvisSpacing.hairline,
                                if (selected) stateColor else JarvisTheme.extended.borderHairline,
                            ),
                            modifier = Modifier.clickable { onSelectState(state) },
                        ) {
                            Text(
                                text = state.displayLabel,
                                style = MaterialTheme.typography.labelSmall,
                                color = if (selected) stateColor else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                            )
                        }
                    }
                }

                // Microphone permission rationale / settings fallback banner (when requested from Home)
                if (uiState.voicePermissionRationaleVisible) {
                    val permanentlyDenied =
                        uiState.voiceTelemetry.permissionStatus == VoicePermissionStatus.PERMANENTLY_DENIED
                    JarvisSurfaceCard(
                        modifier = Modifier.fillMaxWidth(),
                        borderColor = JarvisTheme.extended.warningAccent.copy(alpha = 0.65f),
                        backgroundColor = JarvisTheme.extended.voidBackground.copy(alpha = 0.94f),
                        contentPadding = PaddingValues(12.dp),
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(
                                text = if (permanentlyDenied) {
                                    "Microphone Permission Blocked"
                                } else {
                                    "Allow Foreground Microphone"
                                },
                                style = MaterialTheme.typography.titleSmall,
                                color = JarvisTheme.extended.warningAccent,
                            )
                            Text(
                                text = "Microphone capture runs only while J.A.R.V.I.S. is active in the foreground.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                if (permanentlyDenied) {
                                    JarvisPrimaryButton(
                                        text = "App Settings",
                                        onClick = onOpenAppSettings,
                                        containerColor = JarvisTheme.extended.warningAccent,
                                        contentColor = Color(0xFF050A0E),
                                        modifier = Modifier.weight(1f),
                                    )
                                } else {
                                    JarvisPrimaryButton(
                                        text = "Grant Access",
                                        onClick = onRequestMicPermission,
                                        containerColor = JarvisTheme.extended.emeraldAccent,
                                        contentColor = Color(0xFF050A0E),
                                        modifier = Modifier.weight(1f),
                                    )
                                }
                                JarvisOutlinedButton(
                                    text = "Dismiss",
                                    onClick = onDismissMicRationale,
                                    accentColor = JarvisTheme.extended.textMuted,
                                )
                            }
                        }
                    }
                }

                // Primary Mic + Mute + Text Prompt actions
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(JarvisSpacing.xs),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    val voiceButtonLabel = when {
                        uiState.voiceTelemetry.isSessionActive -> "Stop Live Voice"
                        uiState.coreState == CoreState.MUTED -> "Unmute & Listen"
                        else -> "Start Live Voice"
                    }
                    JarvisPrimaryButton(
                        text = voiceButtonLabel,
                        onClick = onVoiceTrigger,
                        containerColor = if (uiState.voiceTelemetry.isSessionActive) {
                            JarvisTheme.extended.errorAccent
                        } else {
                            accent.primary
                        },
                        contentColor = Color(0xFF050A0E),
                        modifier = Modifier.weight(1f),
                    )

                    Surface(
                        shape = MaterialTheme.shapes.small,
                        color = if (uiState.coreState == CoreState.MUTED) {
                            JarvisTheme.extended.errorAccent.copy(alpha = 0.18f)
                        } else {
                            JarvisPalette.ObsidianSurface
                        },
                        border = BorderStroke(
                            JarvisSpacing.hairline,
                            if (uiState.coreState == CoreState.MUTED) JarvisTheme.extended.errorAccent else JarvisTheme.extended.borderHairline,
                        ),
                    ) {
                        IconButton(onClick = onToggleMute) {
                            Icon(
                                imageVector = if (uiState.coreState == CoreState.MUTED) Icons.Rounded.MicOff else Icons.Rounded.Mic,
                                contentDescription = "Mute toggle",
                                tint = if (uiState.coreState == CoreState.MUTED) JarvisTheme.extended.errorAccent else MaterialTheme.colorScheme.onSurface,
                            )
                        }
                    }

                    JarvisOutlinedButton(
                        text = "Prompt",
                        onClick = onOpenQuickPrompt,
                        accentColor = JarvisTheme.extended.cyanAccent,
                    )
                }
            }
        }
    }
}
