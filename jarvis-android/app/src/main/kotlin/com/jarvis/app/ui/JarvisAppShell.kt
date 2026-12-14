package com.jarvis.app.ui

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.windowsizeclass.WindowWidthSizeClass
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.app.ActivityCompat
import com.jarvis.app.ui.screens.ActivityScreen
import com.jarvis.app.ui.screens.AssistantScreen
import com.jarvis.app.ui.screens.AutomationScreen
import com.jarvis.app.ui.screens.HomeScreen
import com.jarvis.app.ui.screens.MemoryScreen
import com.jarvis.app.ui.screens.SettingsScreen
import com.jarvis.app.ui.screens.ToolsScreen
import com.jarvis.core.designsystem.JarvisBottomNavBar
import com.jarvis.core.designsystem.JarvisConfirmationDialog
import com.jarvis.core.designsystem.JarvisNavRail
import com.jarvis.core.designsystem.JarvisPalette
import com.jarvis.core.designsystem.JarvisPrimaryButton
import com.jarvis.core.designsystem.JarvisSpacing
import com.jarvis.core.designsystem.JarvisTheme
import com.jarvis.core.domain.JarvisDestination
import com.jarvis.core.neuralcore.NeuralCoreStage
import com.jarvis.core.neuralcore.NeuralCoreViewportMode
import com.jarvis.core.state.JarvisAppUiState
import com.jarvis.core.state.JarvisStateController

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun JarvisAppShell(
    uiState: JarvisAppUiState,
    widthSizeClass: WindowWidthSizeClass,
    controller: JarvisStateController,
) {
    val context = LocalContext.current
    val activity = context as? Activity
    val micPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        val showRationale = if (!granted && activity != null) {
            ActivityCompat.shouldShowRequestPermissionRationale(
                activity,
                Manifest.permission.RECORD_AUDIO,
            )
        } else {
            false
        }
        controller.onMicrophonePermissionResult(
            granted = granted,
            shouldShowRationale = showRationale,
            autoStartOnGrant = true,
        )
    }

    val requestMicPermission: () -> Unit = {
        micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
    }

    val openAppSettings: () -> Unit = {
        val intent = Intent(
            Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
            Uri.fromParts("package", context.packageName, null),
        ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        runCatching { context.startActivity(intent) }
    }

    val useNavRail = widthSizeClass != WindowWidthSizeClass.Compact
    val compactNavDestinations = remember {
        listOf(
            JarvisDestination.HOME,
            JarvisDestination.ASSISTANT,
            JarvisDestination.MEMORY,
            JarvisDestination.TOOLS,
            JarvisDestination.SETTINGS,
        )
    }
    val allDestinations = remember { JarvisDestination.entries.toList() }

    val viewportMode = when (uiState.currentDestination) {
        JarvisDestination.HOME -> NeuralCoreViewportMode.HERO
        JarvisDestination.ASSISTANT -> NeuralCoreViewportMode.COMPACT_ORB
        else -> NeuralCoreViewportMode.PAUSED
    }

    val stageModifier = when (viewportMode) {
        NeuralCoreViewportMode.HERO -> Modifier.fillMaxSize()
        NeuralCoreViewportMode.COMPACT_ORB -> Modifier
            .fillMaxWidth()
            .height(210.dp)
        NeuralCoreViewportMode.PAUSED -> Modifier
            .size(1.dp)
            .alpha(0f)
    }

    Scaffold(
        containerColor = JarvisTheme.extended.voidBackground,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        bottomBar = {
            if (!useNavRail) {
                JarvisBottomNavBar(
                    current = uiState.currentDestination,
                    destinations = compactNavDestinations,
                    onSelect = controller::selectDestination,
                )
            }
        },
    ) { innerPadding ->
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
        ) {
            if (useNavRail) {
                JarvisNavRail(
                    current = uiState.currentDestination,
                    destinations = allDestinations,
                    onSelect = controller::selectDestination,
                    modifier = Modifier.fillMaxHeight(),
                )
            }

            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .background(JarvisTheme.extended.voidBackground),
            ) {
                // Single persistent Filament 3D SurfaceView across tab transitions
                NeuralCoreStage(
                    coreState = uiState.coreState,
                    audioEnvelope = uiState.audioEnvelope,
                    audioReactivity = uiState.settings.audioReactivity,
                    reducedMotion = uiState.effectiveReducedMotion,
                    qualityTier = uiState.settings.qualityTier,
                    thermalThrottled = uiState.thermalThrottled,
                    viewportMode = viewportMode,
                    interactiveInspection = viewportMode == NeuralCoreViewportMode.HERO,
                    modifier = stageModifier.align(Alignment.TopCenter),
                )

                val screenInsets = if (useNavRail) {
                    WindowInsets.safeDrawing.only(WindowInsetsSides.Vertical + WindowInsetsSides.End)
                } else {
                    WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal)
                }
                val screenModifier = Modifier
                    .fillMaxSize()
                    .windowInsetsPadding(screenInsets)

                when (uiState.currentDestination) {
                    JarvisDestination.HOME -> HomeScreen(
                        uiState = uiState,
                        showUtilityShortcuts = !useNavRail,
                        onSelectDestination = controller::selectDestination,
                        onSelectState = { controller.setCoreState(it) },
                        onToggleDemoCycle = controller::toggleStateDemoCycle,
                        onVoiceTrigger = controller::startOrToggleLiveVoiceSession,
                        onToggleMute = controller::toggleMute,
                        onOpenQuickPrompt = { controller.setQuickPromptSheetOpen(true) },
                        onRequestMicPermission = requestMicPermission,
                        onOpenAppSettings = openAppSettings,
                        onDismissMicRationale = controller::dismissVoicePermissionRationale,
                        modifier = screenModifier,
                    )

                    JarvisDestination.ASSISTANT -> AssistantScreen(
                        uiState = uiState,
                        onSendPrompt = controller::submitPrompt,
                        onCancelGeneration = controller::cancelAiGeneration,
                        onRetryLastError = controller::retryLastFailedPrompt,
                        onDismissError = controller::dismissAiError,
                        onClearConversation = controller::clearConversation,
                        onToggleLiveVoice = controller::startOrToggleLiveVoiceSession,
                        onStartPushToTalk = controller::startPushToTalk,
                        onReleasePushToTalk = controller::releasePushToTalk,
                        onStopLiveVoice = controller::stopLiveVoiceSession,
                        onInterruptPlayback = controller::interruptVoicePlayback,
                        onToggleMute = controller::toggleMute,
                        onRequestMicPermission = requestMicPermission,
                        onOpenAppSettings = openAppSettings,
                        onDismissMicRationale = controller::dismissVoicePermissionRationale,
                        modifier = screenModifier,
                    )

                    JarvisDestination.MEMORY -> MemoryScreen(
                        uiState = uiState,
                        onCategorySelected = controller::setMemoryFilter,
                        onSearchQueryChange = controller::setMemorySearchQuery,
                        onLoadStateSelected = controller::setMemoryLoadState,
                        onAddEntry = controller::addMemoryEntry,
                        onDeleteEntry = controller::deleteMemoryEntry,
                        onTogglePrivacy = { controller.setPrivacyMode(!uiState.settings.privacyMode) },
                        modifier = screenModifier,
                    )

                    JarvisDestination.TOOLS -> ToolsScreen(
                        uiState = uiState,
                        onSimulateTool = controller::triggerToolSimulation,
                        modifier = screenModifier,
                    )

                    JarvisDestination.AUTOMATION -> AutomationScreen(
                        uiState = uiState,
                        onToggleRule = controller::toggleAutomationRule,
                        onSelectRule = controller::selectAutomationRule,
                        modifier = screenModifier,
                    )

                    JarvisDestination.ACTIVITY -> ActivityScreen(
                        uiState = uiState,
                        onSelectFilter = controller::setActivityFilter,
                        modifier = screenModifier,
                    )

                    JarvisDestination.SETTINGS -> SettingsScreen(
                        uiState = uiState,
                        onSelectAiModel = controller::selectAiModel,
                        onSelectThinkingLevel = controller::setAiThinkingLevel,
                        onStreamingEnabledChange = controller::setAiStreamingEnabled,
                        onTimeoutSecondsChange = controller::setAiTimeoutSeconds,
                        onContextMaxTurnsChange = controller::setContextMaxTurns,
                        onSelectLiveVoiceName = controller::selectLiveVoiceName,
                        onSelectLiveThinkingLevel = controller::selectLiveThinkingLevel,
                        onQualityTierChange = controller::setQualityTier,
                        onReducedMotionChange = controller::setReducedMotion,
                        onAudioReactivityChange = controller::setAudioReactivity,
                        onVoiceModeChange = controller::setVoiceInputMode,
                        onPrivacyModeChange = controller::setPrivacyMode,
                        onHighContrastChange = controller::setHighContrastHud,
                        onToggleOffline = controller::toggleSimulatedOffline,
                        onTriggerError = controller::triggerSimulatedError,
                        onClearFault = controller::clearSimulatedFault,
                        onToggleDemoCycle = controller::toggleStateDemoCycle,
                        modifier = screenModifier,
                    )
                }
            }
        }
    }

    uiState.activeConfirmation?.let { confirmation ->
        JarvisConfirmationDialog(
            prompt = confirmation,
            onApprove = controller::approveConfirmation,
            onReject = controller::rejectConfirmation,
        )
    }

    if (uiState.quickPromptSheetOpen) {
        QuickPromptModalSheet(
            onDismiss = { controller.setQuickPromptSheetOpen(false) },
            onSubmit = { text ->
                controller.setQuickPromptSheetOpen(false)
                controller.submitPrompt(text)
            },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun QuickPromptModalSheet(
    onDismiss: () -> Unit,
    onSubmit: (String) -> Unit,
) {
    var input by remember { mutableStateOf("") }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = JarvisPalette.ObsidianSurface,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = JarvisSpacing.md, vertical = JarvisSpacing.sm),
            verticalArrangement = Arrangement.spacedBy(JarvisSpacing.sm),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "AI Command Prompt",
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                IconButton(onClick = onDismiss) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "Close",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            OutlinedTextField(
                value = input,
                onValueChange = { input = it },
                modifier = Modifier.fillMaxWidth(),
                placeholder = {
                    Text("Ask J.A.R.V.I.S. anything...")
                },
                singleLine = true,
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
            ) {
                JarvisPrimaryButton(
                    text = "Send to Core",
                    onClick = { if (input.isNotBlank()) onSubmit(input) },
                    enabled = input.isNotBlank(),
                )
            }
            Spacer(modifier = Modifier.height(JarvisSpacing.md))
        }
    }
}
