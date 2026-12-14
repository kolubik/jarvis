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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.jarvis.core.designsystem.JarvisPalette
import com.jarvis.core.designsystem.JarvisSectionHeader
import com.jarvis.core.designsystem.JarvisSpacing
import com.jarvis.core.designsystem.JarvisSurfaceCard
import com.jarvis.core.designsystem.JarvisTheme
import com.jarvis.core.state.JarvisAppUiState

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AutomationScreen(
    uiState: JarvisAppUiState,
    onToggleRule: (String) -> Unit,
    onSelectRule: (String?) -> Unit,
    modifier: Modifier = Modifier,
) {
    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = JarvisSpacing.md),
        contentPadding = PaddingValues(vertical = JarvisSpacing.sm),
        verticalArrangement = Arrangement.spacedBy(JarvisSpacing.sm),
    ) {
        item {
            JarvisSectionHeader(
                title = "Automation Pipelines",
                subtitle = "Visual prototype • Background workers deferred to Phase 2",
            )
        }

        items(uiState.automationRules, key = { it.id }) { rule ->
            val accent = if (rule.enabled) JarvisTheme.extended.emeraldAccent else JarvisTheme.extended.offlineMuted

            JarvisSurfaceCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onSelectRule(rule.id) },
                borderColor = accent.copy(alpha = 0.38f),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = rule.scheduleLabel.uppercase(),
                            style = MaterialTheme.typography.labelSmall,
                            color = accent,
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = rule.name,
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                    Switch(
                        checked = rule.enabled,
                        onCheckedChange = { onToggleRule(rule.id) },
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = JarvisPalette.VoidBlack,
                            checkedTrackColor = JarvisTheme.extended.emeraldAccent,
                        ),
                    )
                }

                Spacer(modifier = Modifier.height(10.dp))

                // Visual trigger -> action pipeline block
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Surface(
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(8.dp),
                        color = JarvisPalette.VoidBlack,
                        border = BorderStroke(JarvisSpacing.hairline, JarvisTheme.extended.borderHairline),
                    ) {
                        Column(modifier = Modifier.padding(10.dp)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Bolt,
                                    contentDescription = null,
                                    tint = JarvisTheme.extended.cyanAccent,
                                    modifier = Modifier.size(14.dp),
                                )
                                Text(
                                    text = "TRIGGER",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = JarvisTheme.extended.cyanAccent,
                                )
                            }
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = rule.triggerSummary,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }

                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                        contentDescription = null,
                        tint = accent,
                        modifier = Modifier.size(18.dp),
                    )

                    Surface(
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(8.dp),
                        color = JarvisPalette.VoidBlack,
                        border = BorderStroke(JarvisSpacing.hairline, JarvisTheme.extended.borderHairline),
                    ) {
                        Column(modifier = Modifier.padding(10.dp)) {
                            Text(
                                text = "ACTION",
                                style = MaterialTheme.typography.labelSmall,
                                color = JarvisTheme.extended.emeraldAccent,
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = rule.actionSummary,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }

                if (rule.requiresConfirmation) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Shield,
                            contentDescription = null,
                            tint = JarvisTheme.extended.warningAccent,
                            modifier = Modifier.size(14.dp),
                        )
                        Text(
                            text = "Enforces operator confirmation before action runs",
                            style = MaterialTheme.typography.labelSmall,
                            color = JarvisTheme.extended.warningAccent,
                        )
                    }
                }
            }
        }
    }

    uiState.selectedAutomationRule?.let { selected ->
        ModalBottomSheet(
            onDismissRequest = { onSelectRule(null) },
            containerColor = JarvisPalette.ObsidianSurface,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = JarvisSpacing.md, vertical = JarvisSpacing.sm),
                verticalArrangement = Arrangement.spacedBy(JarvisSpacing.sm),
            ) {
                Text(
                    text = selected.name,
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = "Schedule: ${selected.scheduleLabel} • Status: ${if (selected.enabled) "Active (Simulated)" else "Paused"}",
                    style = MaterialTheme.typography.labelMedium,
                    color = JarvisTheme.extended.cyanAccent,
                )
                JarvisSurfaceCard(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = "TRIGGER CONDITION",
                        style = MaterialTheme.typography.labelSmall,
                        color = JarvisTheme.extended.textMuted,
                    )
                    Text(
                        text = selected.triggerSummary,
                        style = MaterialTheme.typography.bodyLarge,
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = "PIPELINE ACTION",
                        style = MaterialTheme.typography.labelSmall,
                        color = JarvisTheme.extended.textMuted,
                    )
                    Text(
                        text = selected.actionSummary,
                        style = MaterialTheme.typography.bodyLarge,
                    )
                }
                Spacer(modifier = Modifier.height(JarvisSpacing.md))
            }
        }
    }
}
