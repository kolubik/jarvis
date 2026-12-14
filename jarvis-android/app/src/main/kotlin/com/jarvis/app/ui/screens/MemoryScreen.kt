package com.jarvis.app.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.jarvis.core.designsystem.JarvisOutlinedButton
import com.jarvis.core.designsystem.JarvisPalette
import com.jarvis.core.designsystem.JarvisPrimaryButton
import com.jarvis.core.designsystem.JarvisSectionHeader
import com.jarvis.core.designsystem.JarvisSpacing
import com.jarvis.core.designsystem.JarvisStateFeedbackCard
import com.jarvis.core.designsystem.JarvisSurfaceCard
import com.jarvis.core.designsystem.JarvisTheme
import com.jarvis.core.domain.ContentLoadState
import com.jarvis.core.domain.MemoryCategory
import com.jarvis.core.state.JarvisAppUiState

@Composable
fun MemoryScreen(
    uiState: JarvisAppUiState,
    onCategorySelected: (MemoryCategory) -> Unit,
    onSearchQueryChange: (String) -> Unit,
    onLoadStateSelected: (ContentLoadState) -> Unit,
    onAddEntry: (String, String, MemoryCategory) -> Unit,
    onDeleteEntry: (String) -> Unit,
    onTogglePrivacy: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var showAddDialog by remember { mutableStateOf(false) }

    Scaffold(
        modifier = modifier,
        containerColor = Color.Transparent,
        floatingActionButton = {
            FloatingActionButton(
                onClick = { showAddDialog = true },
                containerColor = JarvisTheme.extended.cyanAccent,
                contentColor = Color(0xFF04141A),
            ) {
                Icon(Icons.Rounded.Add, contentDescription = "Add memory")
            }
        },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(horizontal = JarvisSpacing.md, vertical = JarvisSpacing.sm),
            verticalArrangement = Arrangement.spacedBy(JarvisSpacing.sm),
        ) {
            JarvisSectionHeader(
                title = "Memory Vault",
                subtitle = "Simulated local semantic store (${uiState.memoryEntries.size} entries)",
                trailing = {
                    JarvisOutlinedButton(
                        text = if (uiState.settings.privacyMode) "Privacy On" else "Privacy Off",
                        onClick = onTogglePrivacy,
                        accentColor = if (uiState.settings.privacyMode) {
                            JarvisTheme.extended.warningAccent
                        } else {
                            JarvisTheme.extended.cyanAccent
                        },
                    )
                },
            )

            OutlinedTextField(
                value = uiState.memorySearchQuery,
                onValueChange = onSearchQueryChange,
                modifier = Modifier.fillMaxWidth(),
                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                placeholder = { Text("Search memory anchors...") },
                singleLine = true,
            )

            // Category filter strip
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                MemoryCategory.entries.forEach { category ->
                    val selected = category == uiState.memoryCategoryFilter
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = if (selected) JarvisTheme.extended.cyanAccent.copy(alpha = 0.2f) else JarvisPalette.ObsidianSurface,
                        border = BorderStroke(
                            JarvisSpacing.hairline,
                            if (selected) JarvisTheme.extended.cyanAccent else JarvisTheme.extended.borderHairline,
                        ),
                        modifier = Modifier.clickable { onCategorySelected(category) },
                    ) {
                        Text(
                            text = category.label,
                            style = MaterialTheme.typography.labelSmall,
                            color = if (selected) JarvisTheme.extended.cyanAccent else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                        )
                    }
                }
            }

            // State-tester row for Loading / Empty / Error / Ready UI validation
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "VIEW STATE:",
                    style = MaterialTheme.typography.labelSmall,
                    color = JarvisTheme.extended.textMuted,
                )
                ContentLoadState.entries.forEach { state ->
                    val selected = state == uiState.memoryLoadState
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = if (selected) JarvisPalette.ObsidianElevated else Color.Transparent,
                        border = BorderStroke(
                            JarvisSpacing.hairline,
                            if (selected) JarvisTheme.extended.emeraldAccent else JarvisTheme.extended.borderHairline,
                        ),
                        modifier = Modifier.clickable { onLoadStateSelected(state) },
                    ) {
                        Text(
                            text = state.name,
                            style = MaterialTheme.typography.labelSmall,
                            color = if (selected) JarvisTheme.extended.emeraldAccent else JarvisTheme.extended.textMuted,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                        )
                    }
                }
            }

            when (uiState.memoryLoadState) {
                ContentLoadState.LOADING -> JarvisStateFeedbackCard(
                    title = "Indexing Encrypted Vault",
                    message = "Simulated local vector & SQLite recall warm-up...",
                    isLoading = true,
                )

                ContentLoadState.EMPTY -> JarvisStateFeedbackCard(
                    title = "No Memory Anchors Stored",
                    message = "Add a simulated project or preference note using the + button.",
                    actionLabel = "Restore Sample Data",
                    onAction = { onLoadStateSelected(ContentLoadState.READY) },
                )

                ContentLoadState.ERROR -> JarvisStateFeedbackCard(
                    title = "Simulated Vault Read Fault",
                    message = "Keystore unlock timed out in preview mode.",
                    isError = true,
                    actionLabel = "Retry Recall",
                    onAction = { onLoadStateSelected(ContentLoadState.READY) },
                )

                ContentLoadState.READY -> {
                    val itemsList = uiState.filteredMemoryEntries
                    if (itemsList.isEmpty()) {
                        JarvisStateFeedbackCard(
                            title = "No Matches Found",
                            message = "Try clearing your search query or switching category tabs.",
                            actionLabel = "Clear Filters",
                            onAction = {
                                onSearchQueryChange("")
                                onCategorySelected(MemoryCategory.ALL)
                            },
                        )
                    } else {
                        LazyColumn(
                            modifier = Modifier.weight(1f),
                            contentPadding = PaddingValues(bottom = 84.dp),
                            verticalArrangement = Arrangement.spacedBy(JarvisSpacing.xs),
                        ) {
                            items(itemsList, key = { it.id }) { entry ->
                                JarvisSurfaceCard(modifier = Modifier.fillMaxWidth()) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Row(
                                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            Icon(
                                                imageVector = if (uiState.settings.privacyMode) {
                                                    Icons.Rounded.VisibilityOff
                                                } else {
                                                    Icons.Rounded.Lock
                                                },
                                                contentDescription = null,
                                                tint = JarvisTheme.extended.emeraldAccent,
                                            )
                                            Text(
                                                text = "${entry.category.label.uppercase()} · ${entry.updatedAt}",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = JarvisTheme.extended.cyanAccent,
                                            )
                                        }
                                        IconButton(onClick = { onDeleteEntry(entry.id) }) {
                                            Icon(
                                                imageVector = Icons.Rounded.DeleteOutline,
                                                contentDescription = "Delete entry",
                                                tint = JarvisTheme.extended.textMuted,
                                            )
                                        }
                                    }
                                    Text(
                                        text = entry.title,
                                        style = MaterialTheme.typography.titleMedium,
                                        color = MaterialTheme.colorScheme.onSurface,
                                    )
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Text(
                                        text = if (uiState.settings.privacyMode) {
                                            "•••••••••••••••••••• (Masked by Privacy Mode)"
                                        } else {
                                            entry.detail
                                        },
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showAddDialog) {
        AddMemoryDialog(
            onDismiss = { showAddDialog = false },
            onSave = { title, detail, category ->
                showAddDialog = false
                onAddEntry(title, detail, category)
            },
        )
    }
}

@Composable
private fun AddMemoryDialog(
    onDismiss: () -> Unit,
    onSave: (String, String, MemoryCategory) -> Unit,
) {
    var title by remember { mutableStateOf("") }
    var detail by remember { mutableStateOf("") }
    var category by remember { mutableStateOf(MemoryCategory.PROJECTS) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = JarvisPalette.ObsidianSurface,
        title = {
            Text(
                text = "Add Simulated Memory",
                style = MaterialTheme.typography.titleLarge,
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("Title") },
                    singleLine = true,
                )
                OutlinedTextField(
                    value = detail,
                    onValueChange = { detail = it },
                    label = { Text("Detail") },
                    minLines = 2,
                )
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    listOf(
                        MemoryCategory.PROFILE,
                        MemoryCategory.PREFERENCES,
                        MemoryCategory.PROJECTS,
                        MemoryCategory.CONTEXT,
                    ).forEach { cat ->
                        val selected = cat == category
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = if (selected) JarvisTheme.extended.cyanAccent.copy(alpha = 0.2f) else JarvisPalette.VoidBlack,
                            border = BorderStroke(
                                JarvisSpacing.hairline,
                                if (selected) JarvisTheme.extended.cyanAccent else JarvisTheme.extended.borderHairline,
                            ),
                            modifier = Modifier.clickable { category = cat },
                        ) {
                            Text(
                                text = cat.label,
                                style = MaterialTheme.typography.labelSmall,
                                color = if (selected) JarvisTheme.extended.cyanAccent else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            JarvisPrimaryButton(
                text = "Save Entry",
                onClick = { onSave(title, detail, category) },
                enabled = title.isNotBlank() && detail.isNotBlank(),
            )
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        },
    )
}
