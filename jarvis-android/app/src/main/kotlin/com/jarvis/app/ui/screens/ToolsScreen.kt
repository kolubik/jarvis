package com.jarvis.app.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.jarvis.core.designsystem.JarvisOutlinedButton
import com.jarvis.core.designsystem.JarvisPalette
import com.jarvis.core.designsystem.JarvisSectionHeader
import com.jarvis.core.designsystem.JarvisSpacing
import com.jarvis.core.designsystem.JarvisSurfaceCard
import com.jarvis.core.designsystem.JarvisTheme
import com.jarvis.core.designsystem.RiskTierBadge
import com.jarvis.core.designsystem.accentColor
import com.jarvis.core.domain.RiskTier
import com.jarvis.core.domain.ToolCategory
import com.jarvis.core.state.JarvisAppUiState

@Composable
fun ToolsScreen(
    uiState: JarvisAppUiState,
    onSimulateTool: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val grouped = ToolCategory.entries.mapNotNull { category ->
        val list = uiState.tools.filter { it.category == category }
        if (list.isEmpty()) null else category to list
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
                title = "Capabilities & Policy Tiers",
                subtitle = "T0/T1 execute in local sandbox • T2/T3 enforce Confirmation Gate",
            )
        }

        grouped.forEach { (category, tools) ->
            item(key = "cat-${category.name}") {
                Text(
                    text = category.label.uppercase(),
                    style = MaterialTheme.typography.labelMedium,
                    color = JarvisTheme.extended.cyanAccent,
                )
            }

            items(tools, key = { it.id }) { tool ->
                val tierColor = tool.riskTier.accentColor()
                val requiresGate = tool.riskTier == RiskTier.T2 || tool.riskTier == RiskTier.T3

                JarvisSurfaceCard(
                    modifier = Modifier.fillMaxWidth(),
                    borderColor = tierColor.copy(alpha = 0.32f),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RiskTierBadge(riskTier = tool.riskTier)
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = if (tool.permissionGranted) {
                                JarvisTheme.extended.emeraldAccent.copy(alpha = 0.14f)
                            } else {
                                JarvisTheme.extended.warningAccent.copy(alpha = 0.14f)
                            },
                            border = BorderStroke(
                                JarvisSpacing.hairline,
                                if (tool.permissionGranted) {
                                    JarvisTheme.extended.emeraldAccent.copy(alpha = 0.45f)
                                } else {
                                    JarvisTheme.extended.warningAccent.copy(alpha = 0.45f)
                                },
                            ),
                        ) {
                            Text(
                                text = if (tool.permissionGranted) "PERMISSION READY" else "GATE / PROMPT",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (tool.permissionGranted) {
                                    JarvisTheme.extended.emeraldAccent
                                } else {
                                    JarvisTheme.extended.warningAccent
                                },
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = tool.name,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = tool.description,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(modifier = Modifier.height(8.dp))

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(JarvisPalette.VoidBlack, RoundedCornerShape(8.dp))
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = tool.androidApiNote,
                            style = MaterialTheme.typography.labelSmall,
                            color = JarvisTheme.extended.textMuted,
                            modifier = Modifier.weight(1f),
                        )
                        JarvisOutlinedButton(
                            text = if (requiresGate) "Test Gate" else "Simulate",
                            onClick = { onSimulateTool(tool.id) },
                            accentColor = tierColor,
                        )
                    }
                }
            }
        }
    }
}
