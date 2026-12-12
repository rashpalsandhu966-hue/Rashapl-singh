package com.example.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountTree
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.Timeline
import androidx.compose.material.icons.outlined.AccountTree
import androidx.compose.material.icons.outlined.Dashboard
import androidx.compose.material.icons.outlined.Timeline
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.agent.AgentViewModel
import com.example.agent.VoiceLocale

private enum class AppDestination(
    val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector
) {
    DECK(R.string.nav_control_deck, Icons.Filled.Dashboard, Icons.Outlined.Dashboard),
    TIMELINE(R.string.nav_timeline, Icons.Filled.Timeline, Icons.Outlined.Timeline),
    BLUEPRINT(R.string.nav_blueprint, Icons.Filled.AccountTree, Icons.Outlined.AccountTree)
}

@Composable
fun VisionPilotApp(
    viewModel: AgentViewModel,
    userEmail: String,
    onOpenAccessibilitySettings: () -> Unit,
    onRequestScreenCapture: () -> Unit,
    onRequestPermissions: () -> Unit,
    onStartVoiceCommand: () -> Unit,
    onSignOut: () -> Unit
) {
    var currentDestination by rememberSaveable { mutableStateOf(AppDestination.DECK) }

    BackHandler(enabled = currentDestination != AppDestination.DECK) {
        currentDestination = AppDestination.DECK
    }

    val commandText by viewModel.commandText.collectAsStateWithLifecycle()
    val voiceLocale by viewModel.voiceLocale.collectAsStateWithLifecycle()
    val maxSteps by viewModel.maxSteps.collectAsStateWithLifecycle()
    val loopPhase by viewModel.loopPhase.collectAsStateWithLifecycle()
    val statusMessage by viewModel.statusMessage.collectAsStateWithLifecycle()
    val errorMessage by viewModel.errorMessage.collectAsStateWithLifecycle()
    val stepLogs by viewModel.stepLogs.collectAsStateWithLifecycle()
    val lastVisionPlan by viewModel.lastVisionPlan.collectAsStateWithLifecycle()
    val isAccessibilityEnabled by viewModel.isAccessibilityEnabled.collectAsStateWithLifecycle()
    val isScreenCaptureActive by viewModel.isScreenCaptureActive.collectAsStateWithLifecycle()
    val hasMicPermission by viewModel.hasMicPermission.collectAsStateWithLifecycle()
    val latestPreview by viewModel.latestPreview.collectAsStateWithLifecycle()
    val savedWorkflowsState by viewModel.savedWorkflows.collectAsStateWithLifecycle()
    val cloudRunsState by viewModel.cloudRuns.collectAsStateWithLifecycle()

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 600.dp

        Scaffold(
            modifier = Modifier.fillMaxSize(),
            containerColor = MaterialTheme.colorScheme.background,
            contentWindowInsets = WindowInsets.safeDrawing,
            bottomBar = {
                if (!useRail) {
                    NavigationBar(
                        modifier = Modifier.navigationBarsPadding(),
                        containerColor = MaterialTheme.colorScheme.surface
                    ) {
                        AppDestination.entries.forEach { dest ->
                            val selected = currentDestination == dest
                            NavigationBarItem(
                                selected = selected,
                                onClick = { currentDestination = dest },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                        contentDescription = stringResource(dest.labelRes)
                                    )
                                },
                                label = { Text(stringResource(dest.labelRes)) }
                            )
                        }
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (useRail) {
                    NavigationRail(
                        containerColor = MaterialTheme.colorScheme.surface
                    ) {
                        AppDestination.entries.forEach { dest ->
                            val selected = currentDestination == dest
                            NavigationRailItem(
                                selected = selected,
                                onClick = { currentDestination = dest },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                        contentDescription = stringResource(dest.labelRes)
                                    )
                                },
                                label = { Text(stringResource(dest.labelRes)) }
                            )
                        }
                    }
                }

                Box(modifier = Modifier.weight(1f).fillMaxSize()) {
                    when (currentDestination) {
                        AppDestination.DECK -> ControlDeckScreen(
                            userEmail = userEmail,
                            commandText = commandText,
                            voiceLocale = voiceLocale,
                            loopPhase = loopPhase,
                            statusMessage = statusMessage,
                            errorMessage = errorMessage,
                            isAccessibilityEnabled = isAccessibilityEnabled,
                            isScreenCaptureActive = isScreenCaptureActive,
                            hasMicPermission = hasMicPermission,
                            latestPreview = latestPreview,
                            lastPlan = lastVisionPlan,
                            latestStep = stepLogs.lastOrNull(),
                            workflowsState = savedWorkflowsState,
                            onCommandTextChanged = viewModel::updateCommandText,
                            onSelectVoiceLocale = { locale: VoiceLocale ->
                                viewModel.selectVoiceLocale(locale)
                            },
                            onOpenAccessibilitySettings = onOpenAccessibilitySettings,
                            onRequestScreenCapture = onRequestScreenCapture,
                            onRequestMicPermission = onRequestPermissions,
                            onStartVoiceCommand = onStartVoiceCommand,
                            onRunAgent = { viewModel.startAgentCommand(dryRunAnalyzeOnly = false) },
                            onAnalyzeScreen = {
                                if (commandText.isBlank()) {
                                    viewModel.updateCommandText("Describe what is on screen and suggest the primary action")
                                }
                                viewModel.startAgentCommand(dryRunAnalyzeOnly = true)
                            },
                            onStopAgent = viewModel::stopAgentLoop,
                            onPresetSelected = { preset ->
                                viewModel.updateCommandText(preset)
                            },
                            onSaveWorkflow = viewModel::saveCurrentCommandAsWorkflow,
                            onRunWorkflow = viewModel::runSavedWorkflow,
                            onDeleteWorkflow = viewModel::deleteSavedWorkflow,
                            onSignOut = onSignOut
                        )

                        AppDestination.TIMELINE -> TimelineScreen(
                            stepLogs = stepLogs,
                            cloudRunsState = cloudRunsState,
                            onClearHistory = viewModel::clearHistory,
                            onDeleteCloudRun = viewModel::deleteCloudRun
                        )

                        AppDestination.BLUEPRINT -> BlueprintScreen(
                            maxSteps = maxSteps,
                            onMaxStepsChange = viewModel::updateMaxSteps
                        )
                    }
                }
            }
        }
    }
}
