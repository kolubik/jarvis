package com.jarvis.app.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MicOff
import androidx.compose.material.icons.rounded.Send
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.VolumeOff
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.jarvis.core.ai.ProviderConnectionStatus
import com.jarvis.core.designsystem.JarvisOutlinedButton
import com.jarvis.core.designsystem.JarvisPalette
import com.jarvis.core.designsystem.JarvisPrimaryButton
import com.jarvis.core.designsystem.JarvisSpacing
import com.jarvis.core.designsystem.JarvisStateFeedbackCard
import com.jarvis.core.designsystem.JarvisStatusIndicator
import com.jarvis.core.designsystem.JarvisSurfaceCard
import com.jarvis.core.designsystem.JarvisTheme
import com.jarvis.core.designsystem.RiskTierBadge
import com.jarvis.core.designsystem.accent
import com.jarvis.core.domain.AssistantMessage
import com.jarvis.core.domain.CoreState
import com.jarvis.core.domain.MessageSender
import com.jarvis.core.domain.VoiceInputMode
import com.jarvis.core.state.JarvisAppUiState
import com.jarvis.core.voice.VoicePermissionStatus
import com.jarvis.core.voice.VoiceSessionState
import kotlinx.coroutines.delay

@Composable
fun AssistantScreen(
    uiState: JarvisAppUiState,
    onSendPrompt: (String) -> Unit,
    onCancelGeneration: () -> Unit,
    onRetryLastError: () -> Unit,
    onDismissError: () -> Unit,
    onClearConversation: () -> Unit,
    onToggleLiveVoice: () -> Unit,
    onStartPushToTalk: () -> Unit,
    onReleasePushToTalk: () -> Unit,
    onStopLiveVoice: () -> Unit,
    onInterruptPlayback: () -> Unit,
    onToggleMute: () -> Unit,
    onRequestMicPermission: () -> Unit,
    onOpenAppSettings: () -> Unit,
    onDismissMicRationale: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var draft by remember { mutableStateOf("") }
    val listState = rememberLazyListState()
    val clipboardManager = LocalClipboardManager.current
    var copiedMessageId by remember { mutableStateOf<String?>(null) }

    val modelState = uiState.modelManagerState
    val voiceState = uiState.voiceTelemetry
    val lastMsgLength = uiState.messages.lastOrNull()?.content?.length ?: 0

    LaunchedEffect(uiState.messages.size, lastMsgLength) {
        if (uiState.messages.isNotEmpty()) {
            listState.animateScrollToItem(uiState.messages.lastIndex)
        }
    }

    LaunchedEffect(copiedMessageId) {
        if (copiedMessageId != null) {
            delay(1_600L)
            copiedMessageId = null
        }
    }

    val statusColor = when {
        voiceState.sessionState == VoiceSessionState.RECONNECTING -> JarvisTheme.extended.warningAccent
        voiceState.isSessionActive -> JarvisTheme.extended.emeraldAccent
        else -> when (modelState.connectionStatus) {
            ProviderConnectionStatus.READY -> JarvisTheme.extended.emeraldAccent
            ProviderConnectionStatus.CONNECTING,
            ProviderConnectionStatus.STREAMING -> JarvisTheme.extended.cyanAccent
            ProviderConnectionStatus.UNCONFIGURED -> JarvisTheme.extended.warningAccent
            ProviderConnectionStatus.OFFLINE -> JarvisTheme.extended.offlineMuted
            ProviderConnectionStatus.ERROR -> JarvisTheme.extended.errorAccent
        }
    }

    Column(modifier = modifier.fillMaxSize()) {
        // Transparent top window revealing the compact 3D Filament orb behind it
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(172.dp)
                .background(
                    Brush.verticalGradient(
                        listOf(
                            JarvisTheme.extended.voidBackground.copy(alpha = 0.65f),
                            Color.Transparent,
                            JarvisTheme.extended.voidBackground.copy(alpha = 0.94f),
                        ),
                    ),
                )
                .padding(horizontal = JarvisSpacing.md, vertical = JarvisSpacing.sm),
        ) {
            Column(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Assistant Core",
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.onBackground,
                        )
                        val subtitle = if (voiceState.isSessionActive) {
                            "${voiceState.modelId} • ${voiceState.sessionState.label} (${voiceState.voiceName})"
                        } else {
                            "${modelState.selectedModel.displayName} • ${modelState.connectionStatus.label}"
                        }
                        Text(
                            text = subtitle,
                            style = MaterialTheme.typography.bodyMedium,
                            color = statusColor,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        if (uiState.messages.isNotEmpty()) {
                            IconButton(onClick = onClearConversation) {
                                Icon(
                                    imageVector = Icons.Rounded.DeleteOutline,
                                    contentDescription = "Clear conversation",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                        JarvisStatusIndicator(coreState = uiState.coreState, compact = true)
                    }
                }

                // Active transport & live voice telemetry bar
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    val telemetryText = when {
                        voiceState.sessionState == VoiceSessionState.RECONNECTING ->
                            "RECONNECTING LIVE (ATTEMPT ${voiceState.reconnectAttempt})..."
                        voiceState.isSessionActive ->
                            "LIVE ${voiceState.inputRateHz / 1000}kHz -> ${voiceState.outputRateHz / 1000}kHz • ${
                                if (voiceState.speechDetected) "VAD SPEECH" else "FOREGROUND MIC"
                            }"
                        uiState.isAiGenerating ->
                            "STREAMING • THINKING ${modelState.generationConfig.thinkingLevel.wireValue}"
                        else ->
                            "CONTEXT ${uiState.contextMaxTurns} TURNS • VOICE ${voiceState.voiceName.uppercase()}"
                    }
                    Text(
                        text = telemetryText,
                        style = MaterialTheme.typography.labelSmall,
                        color = if (voiceState.speechDetected) JarvisTheme.extended.emeraldAccent else JarvisTheme.extended.textMuted,
                    )
                    modelState.lastUsage?.let { usage ->
                        if (usage.totalTokens > 0 && !voiceState.isSessionActive) {
                            Text(
                                text = "${usage.totalTokens} TOKENS",
                                style = MaterialTheme.typography.labelSmall,
                                color = JarvisTheme.extended.cyanAccent,
                            )
                        }
                    }
                }
            }
        }

        // Conversation sheet container
        Surface(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            color = JarvisTheme.extended.voidBackground,
            shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp),
            border = BorderStroke(JarvisSpacing.hairline, JarvisTheme.extended.borderHairline),
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                // Permission explanation & App Settings fallback banner
                if (uiState.voicePermissionRationaleVisible) {
                    val permanentlyDenied = voiceState.permissionStatus == VoicePermissionStatus.PERMANENTLY_DENIED
                    JarvisSurfaceCard(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = JarvisSpacing.md, vertical = 8.dp),
                        borderColor = JarvisTheme.extended.warningAccent.copy(alpha = 0.65f),
                        backgroundColor = JarvisTheme.extended.warningAccent.copy(alpha = 0.1f),
                        contentPadding = PaddingValues(12.dp),
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(
                                text = if (permanentlyDenied) {
                                    "Microphone Access Disabled in Android Settings"
                                } else {
                                    "Foreground Microphone Permission Required"
                                },
                                style = MaterialTheme.typography.titleSmall,
                                color = JarvisTheme.extended.warningAccent,
                            )
                            Text(
                                text = "J.A.R.V.I.S. uses the microphone strictly while the app is active in the foreground for live Gemini voice conversations. Capture stops automatically when muted, stopped, or backgrounded.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                if (permanentlyDenied) {
                                    JarvisPrimaryButton(
                                        text = "Open App Settings",
                                        onClick = onOpenAppSettings,
                                        containerColor = JarvisTheme.extended.warningAccent,
                                        contentColor = Color(0xFF050A0E),
                                        modifier = Modifier.weight(1f),
                                    )
                                } else {
                                    JarvisPrimaryButton(
                                        text = "Allow Microphone",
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

                if (uiState.messages.isEmpty() && voiceState.interimInputTranscript.isBlank()) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .padding(JarvisSpacing.md),
                        contentAlignment = Alignment.Center,
                    ) {
                        JarvisStateFeedbackCard(
                            title = if (modelState.isConfigured || voiceState.authMode != com.jarvis.core.voice.LiveAuthMode.UNCONFIGURED) {
                                "${modelState.selectedModel.displayName} & ${voiceState.modelId} Ready"
                            } else {
                                "Gateway Credentials Required"
                            },
                            message = if (modelState.isConfigured || voiceState.authMode != com.jarvis.core.voice.LiveAuthMode.UNCONFIGURED) {
                                "Send a text turn or start a real-time Gemini Live bidirectional voice session (English, Russian, or mixed speech)."
                            } else {
                                "Configure JARVIS_AI_BACKEND_URL, JARVIS_LIVE_WS_URL, or debug JARVIS_LOCAL_DEV_GEMINI_KEY in local.properties and rebuild."
                            },
                            isError = !modelState.isConfigured && voiceState.authMode == com.jarvis.core.voice.LiveAuthMode.UNCONFIGURED,
                        )
                    }
                } else {
                    LazyColumn(
                        state = listState,
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth(),
                        contentPadding = PaddingValues(JarvisSpacing.md),
                        verticalArrangement = Arrangement.spacedBy(JarvisSpacing.sm),
                    ) {
                        items(uiState.messages, key = { it.id }) { msg ->
                            ConversationBubble(
                                message = msg,
                                copied = copiedMessageId == msg.id,
                                onCopy = {
                                    clipboardManager.setText(AnnotatedString(msg.content))
                                    copiedMessageId = msg.id
                                },
                            )
                        }
                    }
                }

                // Live interim voice recognition bubble while speaking
                if (voiceState.interimInputTranscript.isNotBlank()) {
                    JarvisSurfaceCard(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = JarvisSpacing.md, vertical = 4.dp),
                        borderColor = JarvisTheme.extended.cyanAccent.copy(alpha = 0.55f),
                        backgroundColor = JarvisPalette.ObsidianElevated,
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.GraphicEq,
                                contentDescription = null,
                                tint = JarvisTheme.extended.cyanAccent,
                                modifier = Modifier.size(16.dp),
                            )
                            Text(
                                text = voiceState.interimInputTranscript,
                                style = MaterialTheme.typography.bodySmall,
                                color = JarvisTheme.extended.cyanAccent,
                            )
                        }
                    }
                }

                // Error banner with Retry / Dismiss
                uiState.aiErrorMessage?.let { errMsg ->
                    JarvisSurfaceCard(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = JarvisSpacing.md, vertical = 6.dp),
                        borderColor = JarvisTheme.extended.errorAccent.copy(alpha = 0.6f),
                        backgroundColor = JarvisTheme.extended.errorAccent.copy(alpha = 0.1f),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Text(
                                text = errMsg,
                                style = MaterialTheme.typography.bodySmall,
                                color = JarvisTheme.extended.errorAccent,
                                modifier = Modifier.weight(1f),
                            )
                            if (uiState.lastFailedPrompt != null && !uiState.isAiGenerating) {
                                JarvisOutlinedButton(
                                    text = "Retry",
                                    onClick = onRetryLastError,
                                    accentColor = JarvisTheme.extended.errorAccent,
                                )
                            }
                            IconButton(
                                onClick = onDismissError,
                                modifier = Modifier.size(28.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Close,
                                    contentDescription = "Dismiss error",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(16.dp),
                                )
                            }
                        }
                    }
                }

                // Live Voice Deck (Continuous toggle or Hold-to-Talk + Interrupt + Stop)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = JarvisSpacing.md, vertical = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (uiState.settings.voiceMode == VoiceInputMode.PUSH_TO_TALK) {
                        val pressed = voiceState.isPushToTalkPressed
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = if (pressed) {
                                JarvisTheme.extended.emeraldAccent.copy(alpha = 0.24f)
                            } else {
                                JarvisPalette.ObsidianElevated
                            },
                            border = BorderStroke(
                                JarvisSpacing.hairline,
                                if (pressed) JarvisTheme.extended.emeraldAccent else JarvisTheme.extended.cyanAccent.copy(alpha = 0.6f),
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .pointerInput(Unit) {
                                    detectTapGestures(
                                        onPress = {
                                            onStartPushToTalk()
                                            try {
                                                tryAwaitRelease()
                                            } finally {
                                                onReleasePushToTalk()
                                            }
                                        },
                                    )
                                },
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                horizontalArrangement = Arrangement.Center,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Mic,
                                    contentDescription = null,
                                    tint = if (pressed) JarvisTheme.extended.emeraldAccent else JarvisTheme.extended.cyanAccent,
                                    modifier = Modifier.size(18.dp),
                                )
                                Text(
                                    text = if (pressed) " Release to Send Speech" else " Hold to Talk (Gemini Live)",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = if (pressed) JarvisTheme.extended.emeraldAccent else MaterialTheme.colorScheme.onSurface,
                                )
                            }
                        }
                    } else {
                        JarvisPrimaryButton(
                            text = when {
                                voiceState.sessionState == VoiceSessionState.RECONNECTING -> "Stop Reconnecting"
                                voiceState.isSessionActive -> "Stop Voice Session"
                                else -> "Start Live Voice"
                            },
                            onClick = {
                                if (voiceState.isSessionActive) onStopLiveVoice() else onToggleLiveVoice()
                            },
                            containerColor = if (voiceState.isSessionActive) {
                                JarvisTheme.extended.errorAccent
                            } else {
                                JarvisTheme.extended.emeraldAccent
                            },
                            contentColor = Color(0xFF050A0E),
                            modifier = Modifier.weight(1f),
                        )
                    }

                    if (voiceState.isSessionActive && voiceState.playbackActive) {
                        JarvisOutlinedButton(
                            text = "Interrupt",
                            onClick = onInterruptPlayback,
                            accentColor = JarvisTheme.extended.warningAccent,
                        )
                    } else if (voiceState.isSessionActive && uiState.settings.voiceMode == VoiceInputMode.PUSH_TO_TALK) {
                        JarvisOutlinedButton(
                            text = "End Live",
                            onClick = onStopLiveVoice,
                            accentColor = JarvisTheme.extended.errorAccent,
                        )
                    }
                }

                // Quick prompt suggestions (shown when not speaking/generating)
                if (!uiState.isAiGenerating && !voiceState.isSessionActive) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                            .padding(horizontal = JarvisSpacing.md, vertical = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        listOf(
                            "Summarize our active neural core capabilities",
                            "Explain how Filament PBR lighting works",
                            "Draft a Kotlin coroutines retry strategy",
                        ).forEach { suggestion ->
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = JarvisPalette.ObsidianSurface,
                                border = BorderStroke(JarvisSpacing.hairline, JarvisTheme.extended.borderHairline),
                                modifier = Modifier.clickable { onSendPrompt(suggestion) },
                            ) {
                                Text(
                                    text = suggestion,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = JarvisTheme.extended.cyanAccent,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                )
                            }
                        }
                    }
                }

                // Bottom composer bar
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(JarvisPalette.ObsidianBase)
                        .padding(horizontal = JarvisSpacing.md, vertical = JarvisSpacing.sm),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    IconButton(onClick = onToggleMute) {
                        Icon(
                            imageVector = if (uiState.coreState == CoreState.MUTED || voiceState.isMuted) {
                                Icons.Rounded.MicOff
                            } else {
                                Icons.Rounded.Mic
                            },
                            contentDescription = "Mute microphone",
                            tint = if (uiState.coreState == CoreState.MUTED || voiceState.isMuted) {
                                JarvisTheme.extended.errorAccent
                            } else {
                                uiState.coreState.accent().primary
                            },
                        )
                    }

                    OutlinedTextField(
                        value = draft,
                        onValueChange = { draft = it },
                        modifier = Modifier.weight(1f),
                        placeholder = {
                            Text(
                                when {
                                    uiState.isAiGenerating -> "Gemini is responding..."
                                    voiceState.isSessionActive -> "Live voice active (${voiceState.sessionState.label})..."
                                    else -> "Message ${modelState.selectedModel.displayName}..."
                                },
                            )
                        },
                        enabled = !uiState.isAiGenerating,
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                        keyboardActions = KeyboardActions(
                            onSend = {
                                if (draft.isNotBlank() && !uiState.isAiGenerating) {
                                    onSendPrompt(draft)
                                    draft = ""
                                }
                            },
                        ),
                    )

                    if (uiState.isAiGenerating) {
                        IconButton(onClick = onCancelGeneration) {
                            Icon(
                                imageVector = Icons.Rounded.Stop,
                                contentDescription = "Cancel generation",
                                tint = JarvisTheme.extended.errorAccent,
                            )
                        }
                    } else {
                        IconButton(
                            onClick = {
                                if (draft.isNotBlank()) {
                                    onSendPrompt(draft)
                                    draft = ""
                                } else {
                                    onToggleLiveVoice()
                                }
                            },
                        ) {
                            Icon(
                                imageVector = if (draft.isNotBlank()) Icons.Rounded.Send else Icons.Rounded.VolumeOff.takeIf { voiceState.isSessionActive } ?: Icons.Rounded.GraphicEq,
                                contentDescription = if (draft.isNotBlank()) "Send message" else "Toggle live voice",
                                tint = JarvisTheme.extended.cyanAccent,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ConversationBubble(
    message: AssistantMessage,
    copied: Boolean,
    onCopy: () -> Unit,
) {
    val alignment = when (message.sender) {
        MessageSender.USER -> Alignment.End
        else -> Alignment.Start
    }
    val borderColor = when {
        message.isError -> JarvisTheme.extended.errorAccent.copy(alpha = 0.65f)
        message.sender == MessageSender.USER -> JarvisTheme.extended.cyanAccent.copy(alpha = 0.45f)
        message.sender == MessageSender.SYSTEM_TOOL -> JarvisTheme.extended.warningAccent.copy(alpha = 0.45f)
        else -> JarvisTheme.extended.borderHairline
    }
    val bgColor = when {
        message.isError -> JarvisTheme.extended.errorAccent.copy(alpha = 0.08f)
        message.sender == MessageSender.USER -> JarvisPalette.ObsidianElevated
        message.sender == MessageSender.SYSTEM_TOOL -> Color(0xFF151822)
        else -> JarvisPalette.ObsidianSurface
    }

    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = alignment,
    ) {
        JarvisSurfaceCard(
            modifier = Modifier.widthIn(max = 336.dp),
            borderColor = borderColor,
            backgroundColor = bgColor,
            contentPadding = PaddingValues(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = when (message.sender) {
                        MessageSender.USER -> "OPERATOR"
                        MessageSender.JARVIS -> message.modelId?.uppercase() ?: "J.A.R.V.I.S."
                        MessageSender.SYSTEM_TOOL -> message.toolTag ?: "TOOL"
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = when {
                        message.isError -> JarvisTheme.extended.errorAccent
                        message.sender == MessageSender.USER -> JarvisTheme.extended.cyanAccent
                        message.sender == MessageSender.SYSTEM_TOOL -> JarvisTheme.extended.warningAccent
                        else -> JarvisTheme.extended.emeraldAccent
                    },
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    if (message.sender == MessageSender.JARVIS && message.content.isNotBlank() && !message.isStreaming) {
                        Icon(
                            imageVector = if (copied) Icons.Rounded.Check else Icons.Rounded.ContentCopy,
                            contentDescription = if (copied) "Copied" else "Copy response",
                            tint = if (copied) JarvisTheme.extended.emeraldAccent else JarvisTheme.extended.textMuted,
                            modifier = Modifier
                                .size(15.dp)
                                .clickable(onClick = onCopy),
                        )
                    }
                    Text(
                        text = if (message.isStreaming) "STREAMING" else message.timestampLabel,
                        style = MaterialTheme.typography.labelSmall,
                        color = if (message.isStreaming) JarvisTheme.extended.cyanAccent else JarvisTheme.extended.textMuted,
                    )
                }
            }

            if (message.riskTier != null) {
                Spacer(modifier = Modifier.height(6.dp))
                RiskTierBadge(riskTier = message.riskTier!!)
            }

            if (message.isStreaming) {
                Spacer(modifier = Modifier.height(6.dp))
                LinearProgressIndicator(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(2.dp),
                    color = JarvisTheme.extended.cyanAccent,
                    trackColor = JarvisPalette.VoidBlack,
                )
            }

            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = message.content.ifBlank {
                    if (message.isStreaming) "Thinking..." else ""
                },
                style = MaterialTheme.typography.bodyMedium,
                color = if (message.isError) {
                    JarvisTheme.extended.errorAccent
                } else {
                    MaterialTheme.colorScheme.onSurface
                },
            )

            if (message.totalTokens != null && message.totalTokens!! > 0 && !message.isStreaming) {
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "${message.totalTokens} total tokens",
                    style = MaterialTheme.typography.labelSmall,
                    color = JarvisTheme.extended.textMuted,
                )
            }
        }
    }
}
