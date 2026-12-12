package com.example.ui

import android.graphics.Bitmap
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.AccessibilityNew
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.BookmarkAdd
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.RadioButtonChecked
import androidx.compose.material.icons.filled.ScreenshotMonitor
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.outlined.MicNone
import androidx.compose.material.icons.outlined.RecordVoiceOver
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.agent.AgentStepLog
import com.example.agent.LoopPhase
import com.example.agent.VisionPlan
import com.example.agent.VoiceLocale
import com.example.data.CloudUiState
import com.example.data.SavedWorkflow
import com.example.ui.theme.MonoTelemetryStyle

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ControlDeckScreen(
    userEmail: String,
    commandText: String,
    voiceLocale: VoiceLocale,
    loopPhase: LoopPhase,
    statusMessage: String,
    errorMessage: String?,
    isAccessibilityEnabled: Boolean,
    isScreenCaptureActive: Boolean,
    hasMicPermission: Boolean,
    latestPreview: Bitmap?,
    lastPlan: VisionPlan?,
    latestStep: AgentStepLog?,
    workflowsState: CloudUiState<List<SavedWorkflow>>,
    onCommandTextChanged: (String) -> Unit,
    onSelectVoiceLocale: (VoiceLocale) -> Unit,
    onOpenAccessibilitySettings: () -> Unit,
    onRequestScreenCapture: () -> Unit,
    onRequestMicPermission: () -> Unit,
    onStartVoiceCommand: () -> Unit,
    onRunAgent: () -> Unit,
    onAnalyzeScreen: () -> Unit,
    onStopAgent: () -> Unit,
    onPresetSelected: (String) -> Unit,
    onSaveWorkflow: (String) -> Unit,
    onRunWorkflow: (SavedWorkflow) -> Unit,
    onDeleteWorkflow: (String) -> Unit,
    onSignOut: () -> Unit,
    modifier: Modifier = Modifier
) {
    var showSaveDialog by remember { mutableStateOf(false) }
    var workflowTitleInput by remember { mutableStateOf("") }

    val isBusy = loopPhase == LoopPhase.OBSERVING ||
        loopPhase == LoopPhase.THINKING ||
        loopPhase == LoopPhase.ACTING ||
        loopPhase == LoopPhase.LISTENING ||
        loopPhase == LoopPhase.WAITING_PROJECTION

    val readyCount = listOf(
        isAccessibilityEnabled,
        isScreenCaptureActive,
        hasMicPermission
    ).count { it }

    if (showSaveDialog) {
        AlertDialog(
            onDismissRequest = { showSaveDialog = false },
            title = { Text("Save Cloud Workflow") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "Command: \"${commandText.trim()}\"",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    OutlinedTextField(
                        value = workflowTitleInput,
                        onValueChange = { if (it.length <= 80) workflowTitleInput = it },
                        label = { Text("Workflow Name") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onSaveWorkflow(workflowTitleInput)
                        workflowTitleInput = ""
                        showSaveDialog = false
                    },
                    enabled = workflowTitleInput.trim().isNotEmpty()
                ) {
                    Text("Save")
                }
            },
            dismissButton = {
                TextButton(onClick = { showSaveDialog = false }) {
                    Text("Cancel")
                }
            }
        )
    }

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 680.dp),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            item {
                HeroTelemetryBanner(
                    userEmail = userEmail,
                    loopPhase = loopPhase,
                    statusMessage = statusMessage,
                    readyCount = readyCount,
                    isBusy = isBusy,
                    onSignOut = onSignOut
                )
            }

            item {
                SystemReadinessRow(
                    isAccessibilityEnabled = isAccessibilityEnabled,
                    isScreenCaptureActive = isScreenCaptureActive,
                    hasMicPermission = hasMicPermission,
                    onOpenAccessibilitySettings = onOpenAccessibilitySettings,
                    onRequestScreenCapture = onRequestScreenCapture,
                    onRequestMicPermission = onRequestMicPermission
                )
            }

            item {
                CommandLauncherCard(
                    commandText = commandText,
                    voiceLocale = voiceLocale,
                    loopPhase = loopPhase,
                    isBusy = isBusy,
                    onCommandTextChanged = onCommandTextChanged,
                    onSelectVoiceLocale = onSelectVoiceLocale,
                    onStartVoiceCommand = onStartVoiceCommand,
                    onRunAgent = onRunAgent,
                    onAnalyzeScreen = onAnalyzeScreen,
                    onStopAgent = onStopAgent,
                    onPresetSelected = onPresetSelected,
                    onOpenSaveDialog = {
                        workflowTitleInput = commandText.trim().take(28)
                        showSaveDialog = true
                    }
                )
            }

            item {
                CloudWorkflowsCard(
                    workflowsState = workflowsState,
                    isBusy = isBusy,
                    onRunWorkflow = onRunWorkflow,
                    onDeleteWorkflow = onDeleteWorkflow
                )
            }

            if (!errorMessage.isNullOrBlank()) {
                item {
                    ErrorAlertBanner(message = errorMessage)
                }
            }

            item {
                LiveObservationCard(
                    latestPreview = latestPreview,
                    lastPlan = lastPlan,
                    latestStep = latestStep
                )
            }
        }
    }
}

@Composable
private fun HeroTelemetryBanner(
    userEmail: String,
    loopPhase: LoopPhase,
    statusMessage: String,
    readyCount: Int,
    isBusy: Boolean,
    onSignOut: () -> Unit
) {
    val infiniteTransition = rememberInfiniteTransition(label = "pulse")
    val pulseScale by infiniteTransition.animateFloat(
        initialValue = 1f,
        targetValue = if (isBusy) 1.35f else 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 850),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulseScale"
    )

    val phaseColor = when (loopPhase) {
        LoopPhase.IDLE -> MaterialTheme.colorScheme.primary
        LoopPhase.LISTENING, LoopPhase.OBSERVING -> MaterialTheme.colorScheme.primary
        LoopPhase.WAITING_PROJECTION, LoopPhase.THINKING -> MaterialTheme.colorScheme.tertiary
        LoopPhase.ACTING, LoopPhase.COMPLETED -> MaterialTheme.colorScheme.secondary
        LoopPhase.STOPPED -> MaterialTheme.colorScheme.onSurfaceVariant
        LoopPhase.ERROR -> MaterialTheme.colorScheme.error
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Box(modifier = Modifier.fillMaxWidth()) {
            Image(
                painter = painterResource(id = R.drawable.img_vision_deck_hero),
                contentDescription = null,
                modifier = Modifier
                    .matchParentSize()
                    .alpha(0.32f),
                contentScale = ContentScale.Crop
            )
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .background(
                        Brush.horizontalGradient(
                            colors = listOf(
                                MaterialTheme.colorScheme.surface.copy(alpha = 0.94f),
                                MaterialTheme.colorScheme.surface.copy(alpha = 0.68f)
                            )
                        )
                    )
            )
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.app_name),
                            style = MaterialTheme.typography.headlineSmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = stringResource(R.string.app_subtitle),
                            style = MonoTelemetryStyle,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = phaseColor.copy(alpha = 0.16f),
                            border = androidx.compose.foundation.BorderStroke(1.dp, phaseColor.copy(alpha = 0.5f))
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(8.dp)
                                        .scale(pulseScale)
                                        .clip(CircleShape)
                                        .background(phaseColor)
                                )
                                Text(
                                    text = loopPhase.label,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = phaseColor
                                )
                            }
                        }

                        IconButton(
                            onClick = onSignOut,
                            modifier = Modifier.testTag("sign_out_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.Logout,
                                contentDescription = "Sign out",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                Text(
                    text = statusMessage,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.AutoAwesome,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.secondary,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = if (readyCount == 3) {
                                "${stringResource(R.string.status_ready)} ($readyCount/3)"
                            } else {
                                "${stringResource(R.string.status_setup_needed)} ($readyCount/3 ready)"
                            },
                            style = MaterialTheme.typography.labelMedium,
                            color = if (readyCount == 3) {
                                MaterialTheme.colorScheme.secondary
                            } else {
                                MaterialTheme.colorScheme.tertiary
                            }
                        )
                    }

                    if (userEmail.isNotBlank()) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.CloudDone,
                                contentDescription = "Signed in account",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(14.dp)
                            )
                            Text(
                                text = userEmail,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SystemReadinessRow(
    isAccessibilityEnabled: Boolean,
    isScreenCaptureActive: Boolean,
    hasMicPermission: Boolean,
    onOpenAccessibilitySettings: () -> Unit,
    onRequestScreenCapture: () -> Unit,
    onRequestMicPermission: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        ReadinessTile(
            title = "Accessibility",
            subtitle = if (isAccessibilityEnabled) "Active" else "Enable",
            isReady = isAccessibilityEnabled,
            icon = Icons.Default.AccessibilityNew,
            onClick = onOpenAccessibilitySettings,
            modifier = Modifier
                .weight(1f)
                .testTag("accessibility_setup_card")
        )
        ReadinessTile(
            title = "Screen",
            subtitle = if (isScreenCaptureActive) "Live" else "Allow",
            isReady = isScreenCaptureActive,
            icon = Icons.Default.ScreenshotMonitor,
            onClick = onRequestScreenCapture,
            modifier = Modifier
                .weight(1f)
                .testTag("capture_setup_card")
        )
        ReadinessTile(
            title = "Voice Mic",
            subtitle = if (hasMicPermission) "Ready" else "Grant",
            isReady = hasMicPermission,
            icon = Icons.Outlined.MicNone,
            onClick = onRequestMicPermission,
            modifier = Modifier
                .weight(1f)
                .testTag("mic_permission_card")
        )
    }
}

@Composable
private fun ReadinessTile(
    title: String,
    subtitle: String,
    isReady: Boolean,
    icon: ImageVector,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val accent = if (isReady) {
        MaterialTheme.colorScheme.secondary
    } else {
        MaterialTheme.colorScheme.tertiary
    }
    val container = if (isReady) {
        MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.28f)
    } else {
        MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f)
    }

    Surface(
        modifier = modifier
            .minimumInteractiveComponentSize()
            .clip(MaterialTheme.shapes.medium)
            .border(
                width = 1.dp,
                color = accent.copy(alpha = if (isReady) 0.55f else 0.35f),
                shape = MaterialTheme.shapes.medium
            )
            .clickable(onClick = onClick),
        color = container
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = title,
                    tint = accent,
                    modifier = Modifier.size(18.dp)
                )
                if (isReady) {
                    Icon(
                        imageVector = Icons.Default.CheckCircle,
                        contentDescription = "$title active",
                        tint = accent,
                        modifier = Modifier.size(15.dp)
                    )
                }
            }
            Text(
                text = title,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = subtitle,
                style = MonoTelemetryStyle,
                color = accent,
                maxLines = 1
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CommandLauncherCard(
    commandText: String,
    voiceLocale: VoiceLocale,
    loopPhase: LoopPhase,
    isBusy: Boolean,
    onCommandTextChanged: (String) -> Unit,
    onSelectVoiceLocale: (VoiceLocale) -> Unit,
    onStartVoiceCommand: () -> Unit,
    onRunAgent: () -> Unit,
    onAnalyzeScreen: () -> Unit,
    onStopAgent: () -> Unit,
    onPresetSelected: (String) -> Unit,
    onOpenSaveDialog: () -> Unit
) {
    val isListening = loopPhase == LoopPhase.LISTENING

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Button(
                    onClick = onStartVoiceCommand,
                    enabled = !isBusy || isListening,
                    shape = CircleShape,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (isListening) {
                            MaterialTheme.colorScheme.tertiary
                        } else {
                            MaterialTheme.colorScheme.primary
                        },
                        contentColor = if (isListening) {
                            MaterialTheme.colorScheme.onTertiary
                        } else {
                            MaterialTheme.colorScheme.onPrimary
                        }
                    ),
                    contentPadding = PaddingValues(0.dp),
                    modifier = Modifier
                        .size(64.dp)
                        .testTag("mic_command_button")
                ) {
                    Icon(
                        imageVector = if (isListening) Icons.Default.RadioButtonChecked else Icons.Default.Mic,
                        contentDescription = "Speak voice command",
                        modifier = Modifier.size(28.dp)
                    )
                }

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = if (isListening) "Listening now…" else "Voice & Command Input",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "Tap mic to speak or type any task below.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                VoiceLocale.entries.forEach { locale ->
                    FilterChip(
                        selected = voiceLocale == locale,
                        onClick = { onSelectVoiceLocale(locale) },
                        label = { Text(locale.label, style = MaterialTheme.typography.labelMedium) },
                        leadingIcon = if (voiceLocale == locale) {
                            {
                                Icon(
                                    imageVector = Icons.Outlined.RecordVoiceOver,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        } else {
                            null
                        }
                    )
                }
            }

            OutlinedTextField(
                value = commandText,
                onValueChange = onCommandTextChanged,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("command_input_field"),
                label = { Text("Agent Command") },
                placeholder = {
                    Text(
                        text = stringResource(R.string.command_placeholder),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                },
                minLines = 2,
                maxLines = 3,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                keyboardActions = KeyboardActions(onSend = { if (!isBusy) onRunAgent() }),
                shape = MaterialTheme.shapes.medium
            )

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                listOf(
                    "Open WhatsApp",
                    "Open Chrome",
                    "Open Settings",
                    "Scroll down",
                    "Go to Home screen"
                ).forEach { preset ->
                    AssistChip(
                        onClick = { onPresetSelected(preset) },
                        label = { Text(preset, style = MaterialTheme.typography.labelMedium) }
                    )
                }
                if (commandText.trim().isNotEmpty()) {
                    OutlinedButton(
                        onClick = onOpenSaveDialog,
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                        modifier = Modifier
                            .height(34.dp)
                            .testTag("save_workflow_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.BookmarkAdd,
                            contentDescription = "Save as workflow",
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(4.dp))
                        Text("Save", style = MaterialTheme.typography.labelMedium)
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (isBusy) {
                    Button(
                        onClick = onStopAgent,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.error,
                            contentColor = MaterialTheme.colorScheme.onError
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .height(50.dp)
                            .testTag("stop_agent_button")
                    ) {
                        Icon(Icons.Default.Stop, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text("Stop Agent Loop")
                    }
                } else {
                    Button(
                        onClick = onRunAgent,
                        modifier = Modifier
                            .weight(1.25f)
                            .height(50.dp)
                            .testTag("run_agent_button")
                    ) {
                        Icon(Icons.Default.PlayArrow, contentDescription = null)
                        Spacer(Modifier.width(6.dp))
                        Text("Run Loop")
                    }

                    FilledTonalButton(
                        onClick = onAnalyzeScreen,
                        modifier = Modifier
                            .weight(1f)
                            .height(50.dp)
                            .testTag("analyze_screen_button")
                    ) {
                        Icon(Icons.Default.Visibility, contentDescription = null)
                        Spacer(Modifier.width(6.dp))
                        Text("Analyze")
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CloudWorkflowsCard(
    workflowsState: CloudUiState<List<SavedWorkflow>>,
    isBusy: Boolean,
    onRunWorkflow: (SavedWorkflow) -> Unit,
    onDeleteWorkflow: (String) -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Saved Cloud Workflows",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Icon(
                    imageVector = Icons.Default.CloudDone,
                    contentDescription = "Synced with Firestore",
                    tint = MaterialTheme.colorScheme.secondary,
                    modifier = Modifier.size(18.dp)
                )
            }

            when (workflowsState) {
                CloudUiState.Loading -> {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                        Text(
                            text = "Syncing saved workflows…",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                is CloudUiState.Error -> {
                    Text(
                        text = workflowsState.message,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.error
                    )
                }
                is CloudUiState.Success -> {
                    val items = workflowsState.data
                    if (items.isEmpty()) {
                        Text(
                            text = "Type a command above and tap Save to keep reusable routines synced to your Google account.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            items.forEach { workflow ->
                                Surface(
                                    shape = MaterialTheme.shapes.small,
                                    color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.35f),
                                    border = androidx.compose.foundation.BorderStroke(
                                        1.dp,
                                        MaterialTheme.colorScheme.secondary.copy(alpha = 0.4f)
                                    )
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier
                                            .clickable(enabled = !isBusy) { onRunWorkflow(workflow) }
                                            .padding(start = 10.dp, end = 4.dp, top = 4.dp, bottom = 4.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.PlayArrow,
                                            contentDescription = "Run ${workflow.title}",
                                            tint = MaterialTheme.colorScheme.secondary,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Spacer(Modifier.width(4.dp))
                                        Text(
                                            text = "${workflow.title} (${workflow.runCount})",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                        IconButton(
                                            onClick = { onDeleteWorkflow(workflow.id) },
                                            modifier = Modifier.size(28.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.Close,
                                                contentDescription = "Delete ${workflow.title}",
                                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                                modifier = Modifier.size(14.dp)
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
    }
}

@Composable
private fun ErrorAlertBanner(message: String) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.errorContainer,
        border = androidx.compose.foundation.BorderStroke(
            width = 1.dp,
            color = MaterialTheme.colorScheme.error.copy(alpha = 0.5f)
        )
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.Default.ErrorOutline,
                contentDescription = "Error",
                tint = MaterialTheme.colorScheme.error
            )
            Text(
                text = message,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onErrorContainer
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun LiveObservationCard(
    latestPreview: Bitmap?,
    lastPlan: VisionPlan?,
    latestStep: AgentStepLog?
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Live Vision & Action Output",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                if (lastPlan != null) {
                    Text(
                        text = "${lastPlan.modelUsed} · ${lastPlan.latencyMs}ms",
                        style = MonoTelemetryStyle,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(14.dp),
                verticalAlignment = Alignment.Top
            ) {
                ScreenPreviewWithTargets(
                    bitmap = latestStep?.previewBitmap ?: latestPreview,
                    actions = latestStep?.actions ?: lastPlan?.actions.orEmpty(),
                    screenWidth = latestStep?.screenWidth ?: 1080,
                    screenHeight = latestStep?.screenHeight ?: 2400,
                    modifier = Modifier.width(104.dp)
                )

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = lastPlan?.thought
                            ?: "Start a command or tap Analyze to inspect what Gemini Vision sees on screen and preview JSON tap/swipe coordinates.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = if (lastPlan != null) {
                            MaterialTheme.colorScheme.onSurface
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        }
                    )

                    AnimatedVisibility(visible = lastPlan != null) {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            lastPlan?.actions?.forEach { action ->
                                Surface(
                                    shape = MaterialTheme.shapes.small,
                                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
                                ) {
                                    Text(
                                        text = action.formatSignature(),
                                        style = MonoTelemetryStyle,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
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
