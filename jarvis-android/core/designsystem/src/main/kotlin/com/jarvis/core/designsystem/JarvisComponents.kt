package com.jarvis.core.designsystem

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoMode
import androidx.compose.material.icons.rounded.ChatBubbleOutline
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Hub
import androidx.compose.material.icons.rounded.Inbox
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.jarvis.core.domain.ConfirmationPrompt
import com.jarvis.core.domain.CoreState
import com.jarvis.core.domain.JarvisDestination
import com.jarvis.core.domain.RiskTier

@Composable
fun JarvisSurfaceCard(
    modifier: Modifier = Modifier,
    borderColor: Color = JarvisTheme.extended.borderHairline,
    backgroundColor: Color = JarvisTheme.extended.surfaceGlass,
    contentPadding: PaddingValues = PaddingValues(JarvisSpacing.md),
    content: @Composable ColumnScope.() -> Unit,
) {
    val strokeWidth = if (JarvisTheme.extended.highContrastMode) {
        JarvisSpacing.highContrastHairline
    } else {
        JarvisSpacing.hairline
    }

    Surface(
        modifier = modifier,
        shape = MaterialTheme.shapes.medium,
        color = backgroundColor,
        border = BorderStroke(strokeWidth, borderColor),
        tonalElevation = 0.dp,
    ) {
        Column(
            modifier = Modifier.padding(contentPadding),
            content = content,
        )
    }
}

@Composable
fun JarvisStatusIndicator(
    coreState: CoreState,
    modifier: Modifier = Modifier,
    compact: Boolean = false,
) {
    val accent = coreState.accent()
    val animatedAccent by animateColorAsState(
        targetValue = accent.primary,
        animationSpec = tween(durationMillis = 280),
        label = "statusAccent",
    )

    Row(
        modifier = modifier
            .clip(RoundedCornerShape(8.dp))
            .background(animatedAccent.copy(alpha = 0.12f))
            .border(
                width = JarvisSpacing.hairline,
                color = animatedAccent.copy(alpha = 0.45f),
                shape = RoundedCornerShape(8.dp),
            )
            .padding(
                horizontal = if (compact) 8.dp else 10.dp,
                vertical = if (compact) 4.dp else 6.dp,
            ),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Box(
            modifier = Modifier
                .size(7.dp)
                .clip(CircleShape)
                .background(animatedAccent),
        )
        Text(
            text = if (compact) coreState.displayLabel else "${accent.statusCode} · ${coreState.displayLabel}",
            style = MaterialTheme.typography.labelSmall,
            color = animatedAccent,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
fun RiskTierBadge(
    riskTier: RiskTier,
    modifier: Modifier = Modifier,
) {
    val color = riskTier.accentColor()
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(6.dp))
            .background(color.copy(alpha = 0.14f))
            .border(JarvisSpacing.hairline, color.copy(alpha = 0.45f), RoundedCornerShape(6.dp))
            .padding(horizontal = 7.dp, vertical = 3.dp),
    ) {
        Text(
            text = "${riskTier.code} · ${riskTier.label.uppercase()}",
            style = MaterialTheme.typography.labelSmall,
            color = color,
            maxLines = 1,
        )
    }
}

@Composable
fun JarvisSectionHeader(
    title: String,
    subtitle: String? = null,
    modifier: Modifier = Modifier,
    trailing: (@Composable () -> Unit)? = null,
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onBackground,
            )
            if (!subtitle.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        if (trailing != null) {
            Spacer(modifier = Modifier.width(JarvisSpacing.sm))
            trailing()
        }
    }
}

@Composable
fun JarvisPrimaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    containerColor: Color = MaterialTheme.colorScheme.primary,
    contentColor: Color = MaterialTheme.colorScheme.onPrimary,
) {
    Button(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier,
        shape = MaterialTheme.shapes.small,
        colors = ButtonDefaults.buttonColors(
            containerColor = containerColor,
            contentColor = contentColor,
        ),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelLarge,
        )
    }
}

@Composable
fun JarvisOutlinedButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    accentColor: Color = MaterialTheme.colorScheme.primary,
) {
    OutlinedButton(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier,
        shape = MaterialTheme.shapes.small,
        border = BorderStroke(JarvisSpacing.hairline, accentColor.copy(alpha = 0.55f)),
        colors = ButtonDefaults.outlinedButtonColors(contentColor = accentColor),
        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelLarge,
        )
    }
}

@Composable
fun JarvisTelemetryTile(
    label: String,
    value: String,
    accentColor: Color,
    modifier: Modifier = Modifier,
) {
    JarvisSurfaceCard(
        modifier = modifier,
        borderColor = accentColor.copy(alpha = 0.28f),
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
    ) {
        Text(
            text = label.uppercase(),
            style = MaterialTheme.typography.labelSmall,
            color = JarvisTheme.extended.textMuted,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = value,
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
fun JarvisStateFeedbackCard(
    title: String,
    message: String,
    isLoading: Boolean = false,
    isError: Boolean = false,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val border = if (isError) JarvisTheme.extended.errorAccent.copy(alpha = 0.55f) else JarvisTheme.extended.borderHairline
    JarvisSurfaceCard(
        modifier = modifier.fillMaxWidth(),
        borderColor = border,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = JarvisSpacing.md),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(JarvisSpacing.xs),
        ) {
            when {
                isLoading -> CircularProgressIndicator(
                    modifier = Modifier.size(28.dp),
                    color = JarvisTheme.extended.cyanAccent,
                    strokeWidth = 2.5.dp,
                )
                isError -> Icon(
                    imageVector = Icons.Rounded.ErrorOutline,
                    contentDescription = null,
                    tint = JarvisTheme.extended.errorAccent,
                    modifier = Modifier.size(28.dp),
                )
                else -> Icon(
                    imageVector = Icons.Rounded.Inbox,
                    contentDescription = null,
                    tint = JarvisTheme.extended.textMuted,
                    modifier = Modifier.size(28.dp),
                )
            }
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                text = message,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (actionLabel != null && onAction != null) {
                Spacer(modifier = Modifier.height(4.dp))
                JarvisOutlinedButton(
                    text = actionLabel,
                    onClick = onAction,
                    accentColor = if (isError) JarvisTheme.extended.errorAccent else JarvisTheme.extended.cyanAccent,
                )
            }
        }
    }
}

@Composable
fun JarvisConfirmationDialog(
    prompt: ConfirmationPrompt,
    onApprove: () -> Unit,
    onReject: () -> Unit,
) {
    val tierColor = prompt.riskTier.accentColor()
    AlertDialog(
        onDismissRequest = onReject,
        containerColor = JarvisPalette.ObsidianSurface,
        shape = MaterialTheme.shapes.large,
        icon = {
            Icon(
                imageVector = Icons.Rounded.Security,
                contentDescription = null,
                tint = tierColor,
            )
        },
        title = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                RiskTierBadge(riskTier = prompt.riskTier)
                Text(
                    text = prompt.actionTitle,
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = prompt.summary,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                JarvisSurfaceCard(
                    backgroundColor = JarvisPalette.VoidBlack,
                    borderColor = tierColor.copy(alpha = 0.4f),
                    contentPadding = PaddingValues(10.dp),
                ) {
                    Text(
                        text = "TARGET: ${prompt.targetPackageOrEndpoint}",
                        style = MaterialTheme.typography.labelSmall,
                        color = tierColor,
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "DIGEST: ${prompt.argsDigestPreview}",
                        style = MaterialTheme.typography.labelSmall,
                        color = JarvisTheme.extended.textMuted,
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "SIMULATED GATE • NO REAL DEVICE ACTION EXECUTED",
                        style = MaterialTheme.typography.labelSmall,
                        color = JarvisPalette.EmeraldBright,
                    )
                }
            }
        },
        confirmButton = {
            JarvisPrimaryButton(
                text = "Approve (Simulated)",
                onClick = onApprove,
                containerColor = tierColor,
                contentColor = Color(0xFF0A0D12),
            )
        },
        dismissButton = {
            TextButton(onClick = onReject) {
                Text(
                    text = "Deny",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
    )
}

fun JarvisDestination.icon(): ImageVector = when (this) {
    JarvisDestination.HOME -> Icons.Rounded.Hub
    JarvisDestination.ASSISTANT -> Icons.Rounded.ChatBubbleOutline
    JarvisDestination.MEMORY -> Icons.Rounded.Memory
    JarvisDestination.TOOLS -> Icons.Rounded.Terminal
    JarvisDestination.AUTOMATION -> Icons.Rounded.AutoMode
    JarvisDestination.ACTIVITY -> Icons.Rounded.History
    JarvisDestination.SETTINGS -> Icons.Rounded.Settings
}

@Composable
fun JarvisBottomNavBar(
    current: JarvisDestination,
    destinations: List<JarvisDestination>,
    onSelect: (JarvisDestination) -> Unit,
    modifier: Modifier = Modifier,
) {
    NavigationBar(
        modifier = modifier,
        containerColor = JarvisPalette.ObsidianBase.copy(alpha = 0.96f),
        tonalElevation = 0.dp,
    ) {
        destinations.forEach { destination ->
            val selected = destination == current
            NavigationBarItem(
                selected = selected,
                onClick = { onSelect(destination) },
                icon = {
                    Icon(
                        imageVector = destination.icon(),
                        contentDescription = destination.label,
                    )
                },
                label = {
                    Text(
                        text = destination.label,
                        style = MaterialTheme.typography.labelSmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                },
                colors = NavigationBarItemDefaults.colors(
                    selectedIconColor = JarvisTheme.extended.cyanAccent,
                    selectedTextColor = JarvisTheme.extended.cyanAccent,
                    indicatorColor = JarvisTheme.extended.cyanAccent.copy(alpha = 0.16f),
                    unselectedIconColor = JarvisTheme.extended.textMuted,
                    unselectedTextColor = JarvisTheme.extended.textMuted,
                ),
            )
        }
    }
}

@Composable
fun JarvisNavRail(
    current: JarvisDestination,
    destinations: List<JarvisDestination>,
    onSelect: (JarvisDestination) -> Unit,
    modifier: Modifier = Modifier,
) {
    NavigationRail(
        modifier = modifier,
        containerColor = JarvisPalette.ObsidianBase.copy(alpha = 0.96f),
    ) {
        Spacer(modifier = Modifier.height(12.dp))
        destinations.forEach { destination ->
            val selected = destination == current
            NavigationRailItem(
                selected = selected,
                onClick = { onSelect(destination) },
                icon = {
                    Icon(
                        imageVector = destination.icon(),
                        contentDescription = destination.label,
                    )
                },
                label = {
                    Text(
                        text = destination.label,
                        style = MaterialTheme.typography.labelSmall,
                        maxLines = 1,
                    )
                },
                colors = NavigationRailItemDefaults.colors(
                    selectedIconColor = JarvisTheme.extended.cyanAccent,
                    selectedTextColor = JarvisTheme.extended.cyanAccent,
                    indicatorColor = JarvisTheme.extended.cyanAccent.copy(alpha = 0.16f),
                    unselectedIconColor = JarvisTheme.extended.textMuted,
                    unselectedTextColor = JarvisTheme.extended.textMuted,
                ),
            )
        }
    }
}
