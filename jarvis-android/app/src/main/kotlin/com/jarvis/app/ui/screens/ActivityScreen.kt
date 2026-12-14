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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import com.jarvis.core.designsystem.JarvisPalette
import com.jarvis.core.designsystem.JarvisSectionHeader
import com.jarvis.core.designsystem.JarvisSpacing
import com.jarvis.core.designsystem.JarvisStateFeedbackCard
import com.jarvis.core.designsystem.JarvisSurfaceCard
import com.jarvis.core.designsystem.JarvisTheme
import com.jarvis.core.designsystem.RiskTierBadge
import com.jarvis.core.domain.ActivityKind
import com.jarvis.core.state.JarvisAppUiState

@Composable
fun ActivityScreen(
    uiState: JarvisAppUiState,
    onSelectFilter: (ActivityKind?) -> Unit,
    modifier: Modifier = Modifier,
) {
    var expandedId by remember { mutableStateOf<String?>(null) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = JarvisSpacing.md, vertical = JarvisSpacing.sm),
        verticalArrangement = Arrangement.spacedBy(JarvisSpacing.sm),
    ) {
        JarvisSectionHeader(
            title = "Audit & Activity Log",
            subtitle = "Chronological trace of simulated voice, tools, and policy gates",
        )

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            FilterChipItem(
                label = "All",
                selected = uiState.activityFilter == null,
                onClick = { onSelectFilter(null) },
            )
            ActivityKind.entries.forEach { kind ->
                FilterChipItem(
                    label = kind.label,
                    selected = uiState.activityFilter == kind,
                    onClick = { onSelectFilter(kind) },
                )
            }
        }

        val events = uiState.filteredActivityEvents
        if (events.isEmpty()) {
            JarvisStateFeedbackCard(
                title = "No Events in Filter",
                message = "Trigger a voice turn, tool simulation, or core state change to populate this stream.",
                actionLabel = "Show All Events",
                onAction = { onSelectFilter(null) },
            )
        } else {
            LazyColumn(
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(bottom = JarvisSpacing.lg),
                verticalArrangement = Arrangement.spacedBy(JarvisSpacing.xs),
            ) {
                items(events, key = { it.id }) { evt ->
                    val kindColor = when (evt.kind) {
                        ActivityKind.VOICE -> JarvisTheme.extended.cyanAccent
                        ActivityKind.TOOL -> JarvisTheme.extended.emeraldAccent
                        ActivityKind.SECURITY -> JarvisTheme.extended.warningAccent
                        ActivityKind.SYSTEM -> JarvisPalette.IndigoMuted
                    }
                    val expanded = expandedId == evt.id

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.Top,
                    ) {
                        // Timeline dot + stem
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier.padding(top = 14.dp, end = 10.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(9.dp)
                                    .clip(CircleShape)
                                    .background(kindColor),
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Box(
                                modifier = Modifier
                                    .width(2.dp)
                                    .height(if (expanded) 96.dp else 44.dp)
                                    .background(JarvisTheme.extended.borderHairline),
                            )
                        }

                        JarvisSurfaceCard(
                            modifier = Modifier
                                .weight(1f)
                                .clickable { expandedId = if (expanded) null else evt.id },
                            borderColor = kindColor.copy(alpha = 0.30f),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = "${evt.kind.label.uppercase()} · ${evt.timestamp}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = kindColor,
                                )
                                evt.riskTier?.let { RiskTierBadge(riskTier = it) }
                            }
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = evt.title,
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            Text(
                                text = evt.summary,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            if (expanded) {
                                Spacer(modifier = Modifier.height(8.dp))
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .background(JarvisPalette.VoidBlack, RoundedCornerShape(8.dp))
                                        .padding(10.dp),
                                ) {
                                    Text(
                                        text = evt.payloadPreview,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = JarvisTheme.extended.cyanAccent,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun FilterChipItem(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = if (selected) JarvisTheme.extended.cyanAccent.copy(alpha = 0.2f) else JarvisPalette.ObsidianSurface,
        border = BorderStroke(
            JarvisSpacing.hairline,
            if (selected) JarvisTheme.extended.cyanAccent else JarvisTheme.extended.borderHairline,
        ),
        modifier = Modifier.clickable(onClick = onClick),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = if (selected) JarvisTheme.extended.cyanAccent else MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
        )
    }
}
