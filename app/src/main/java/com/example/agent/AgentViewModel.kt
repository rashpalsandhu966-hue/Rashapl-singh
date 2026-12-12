package com.example.agent

import android.graphics.Bitmap
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.AgentRunRecord
import com.example.data.CloudUiState
import com.example.data.SavedWorkflow
import com.example.data.VisionPilotRepository
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

sealed interface AgentUiEvent {
    data object RequestScreenCapture : AgentUiEvent
    data object OpenAccessibilitySettings : AgentUiEvent
    data class ShowMessage(val message: String) : AgentUiEvent
}

class AgentViewModel(
    private val repository: VisionPilotRepository,
    private val currentUserId: String
) : ViewModel() {

    companion object {
        private const val TAG = "AgentViewModel"
        private const val STOP_TIMEOUT_MS = 5000L
    }

    private val brain by lazy { GeminiVisionBrain() }
    private var activeJob: Job? = null
    private var pendingCommandAfterProjection: String? = null
    private var pendingAnalyzeOnlyAfterProjection: Boolean = false

    val isAccessibilityEnabled: StateFlow<Boolean> = AiAgentService.isConnectedFlow
    val isScreenCaptureActive: StateFlow<Boolean> = ScreenCaptureService.isCapturingFlow
    val latestPreview: StateFlow<Bitmap?> = ScreenCaptureService.latestPreviewFlow

    val savedWorkflows: StateFlow<CloudUiState<List<SavedWorkflow>>> =
        repository.observeWorkflows(currentUserId)
            .map<List<SavedWorkflow>, CloudUiState<List<SavedWorkflow>>> { CloudUiState.Success(it) }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                val rootError = firestoreError ?: error
                Log.w(TAG, "Error observing workflows", rootError)
                emit(CloudUiState.Error(rootError.message ?: "Failed to load saved workflows."))
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
                initialValue = CloudUiState.Loading
            )

    val cloudRuns: StateFlow<CloudUiState<List<AgentRunRecord>>> =
        repository.observeRuns(currentUserId)
            .map<List<AgentRunRecord>, CloudUiState<List<AgentRunRecord>>> { CloudUiState.Success(it) }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                val rootError = firestoreError ?: error
                Log.w(TAG, "Error observing run history", rootError)
                emit(CloudUiState.Error(rootError.message ?: "Failed to load run history."))
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
                initialValue = CloudUiState.Loading
            )

    private val _commandText = MutableStateFlow("")
    val commandText: StateFlow<String> = _commandText.asStateFlow()

    private val _voiceLocale = MutableStateFlow(VoiceLocale.ENGLISH_IN)
    val voiceLocale: StateFlow<VoiceLocale> = _voiceLocale.asStateFlow()

    private val _maxSteps = MutableStateFlow(8)
    val maxSteps: StateFlow<Int> = _maxSteps.asStateFlow()

    private val _loopPhase = MutableStateFlow(LoopPhase.IDLE)
    val loopPhase: StateFlow<LoopPhase> = _loopPhase.asStateFlow()

    private val _statusMessage = MutableStateFlow("Ready for a voice or text command.")
    val statusMessage: StateFlow<String> = _statusMessage.asStateFlow()

    private val _errorMessage = MutableStateFlow<String?>(null)
    val errorMessage: StateFlow<String?> = _errorMessage.asStateFlow()

    private val _stepLogs = MutableStateFlow<List<AgentStepLog>>(emptyList())
    val stepLogs: StateFlow<List<AgentStepLog>> = _stepLogs.asStateFlow()

    private val _lastVisionPlan = MutableStateFlow<VisionPlan?>(null)
    val lastVisionPlan: StateFlow<VisionPlan?> = _lastVisionPlan.asStateFlow()

    private val _hasMicPermission = MutableStateFlow(false)
    val hasMicPermission: StateFlow<Boolean> = _hasMicPermission.asStateFlow()

    private val _hasNotificationPermission = MutableStateFlow(true)
    val hasNotificationPermission: StateFlow<Boolean> = _hasNotificationPermission.asStateFlow()

    private val _events = MutableSharedFlow<AgentUiEvent>(extraBufferCapacity = 4)
    val events: SharedFlow<AgentUiEvent> = _events.asSharedFlow()

    fun updateCommandText(value: String) {
        _commandText.value = value
    }

    fun selectVoiceLocale(locale: VoiceLocale) {
        _voiceLocale.value = locale
    }

    fun updateMaxSteps(steps: Int) {
        _maxSteps.value = steps.coerceIn(1, 15)
    }

    fun updatePermissions(micGranted: Boolean, notificationGranted: Boolean) {
        _hasMicPermission.value = micGranted
        _hasNotificationPermission.value = notificationGranted
    }

    fun onVoiceListeningStarted() {
        _errorMessage.value = null
        _loopPhase.value = LoopPhase.LISTENING
        _statusMessage.value = "Listening (${_voiceLocale.value.label})…"
    }

    fun onVoiceRecognized(spokenText: String) {
        _commandText.value = spokenText
        _statusMessage.value = "Heard: \"$spokenText\""
        startAgentCommand(spokenText, dryRunAnalyzeOnly = false)
    }

    fun onVoiceError(reason: String) {
        if (_loopPhase.value == LoopPhase.LISTENING) {
            _loopPhase.value = LoopPhase.IDLE
        }
        _statusMessage.value = reason
    }

    fun saveCurrentCommandAsWorkflow(title: String) {
        val cleanTitle = title.trim()
        val cleanCommand = _commandText.value.trim()
        if (cleanTitle.isEmpty() || cleanTitle.length > 80) {
            _errorMessage.value = "Workflow title must be between 1 and 80 characters."
            return
        }
        if (cleanCommand.isEmpty() || cleanCommand.length > 500) {
            _errorMessage.value = "Command must be between 1 and 500 characters to save."
            return
        }

        viewModelScope.launch {
            val result = repository.saveWorkflow(
                userId = currentUserId,
                title = cleanTitle,
                command = cleanCommand,
                voiceLocale = _voiceLocale.value.code
            )
            result.onSuccess {
                _events.tryEmit(AgentUiEvent.ShowMessage("Saved \"$cleanTitle\" to cloud"))
            }.onFailure { err ->
                _errorMessage.value = err.localizedMessage ?: "Failed to save workflow."
            }
        }
    }

    fun runSavedWorkflow(workflow: SavedWorkflow) {
        val locale = VoiceLocale.entries.firstOrNull { it.code == workflow.voiceLocale }
            ?: VoiceLocale.ENGLISH_IN
        _voiceLocale.value = locale
        _commandText.value = workflow.command

        viewModelScope.launch {
            repository.incrementWorkflowRunCount(currentUserId, workflow.id)
        }
        startAgentCommand(workflow.command, dryRunAnalyzeOnly = false)
    }

    fun deleteSavedWorkflow(workflowId: String) {
        viewModelScope.launch {
            repository.deleteWorkflow(currentUserId, workflowId)
                .onFailure { err ->
                    _errorMessage.value = err.localizedMessage ?: "Failed to delete workflow."
                }
        }
    }

    fun deleteCloudRun(runId: String) {
        viewModelScope.launch {
            repository.deleteRunRecord(currentUserId, runId)
                .onFailure { err ->
                    _errorMessage.value = err.localizedMessage ?: "Failed to delete run record."
                }
        }
    }

    fun startAgentCommand(command: String = _commandText.value, dryRunAnalyzeOnly: Boolean = false) {
        val trimmed = command.trim()
        if (trimmed.isEmpty()) {
            _errorMessage.value = "Enter or speak a command first."
            return
        }

        if (!dryRunAnalyzeOnly && !AiAgentService.isRunning) {
            _errorMessage.value = "Enable VisionPilot Accessibility Service first so gestures can run."
            _events.tryEmit(AgentUiEvent.OpenAccessibilitySettings)
            return
        }

        _errorMessage.value = null
        if (ScreenCaptureService.instance == null || !ScreenCaptureService.isCapturingFlow.value) {
            pendingCommandAfterProjection = trimmed
            pendingAnalyzeOnlyAfterProjection = dryRunAnalyzeOnly
            _loopPhase.value = LoopPhase.WAITING_PROJECTION
            _statusMessage.value = "Allow screen capture to let Gemini see the display…"
            _events.tryEmit(AgentUiEvent.RequestScreenCapture)
            return
        }

        launchLoop(trimmed, dryRunAnalyzeOnly)
    }

    fun onScreenCapturePermissionResult(granted: Boolean) {
        if (!granted) {
            pendingCommandAfterProjection = null
            _loopPhase.value = LoopPhase.ERROR
            _errorMessage.value = "Screen capture permission was denied."
            _statusMessage.value = "Screen capture permission is required."
            return
        }

        val command = pendingCommandAfterProjection
        val analyzeOnly = pendingAnalyzeOnlyAfterProjection
        pendingCommandAfterProjection = null
        pendingAnalyzeOnlyAfterProjection = false

        if (command != null) {
            viewModelScope.launch {
                _loopPhase.value = LoopPhase.OBSERVING
                _statusMessage.value = "Initializing virtual display stream…"
                var waited = 0
                while (ScreenCaptureService.instance == null && waited < 25) {
                    delay(120L)
                    waited++
                }
                delay(700L)
                launchLoop(command, analyzeOnly)
            }
        } else {
            _loopPhase.value = LoopPhase.IDLE
            _statusMessage.value = "Screen capture active. Ready for commands."
        }
    }

    fun stopAgentLoop() {
        val currentCmd = _commandText.value.trim()
        val stepsTaken = _stepLogs.value.size
        val lastStep = _stepLogs.value.lastOrNull()
        activeJob?.cancel()
        activeJob = null
        _loopPhase.value = LoopPhase.STOPPED
        _statusMessage.value = "Agent loop stopped by user."

        if (currentCmd.isNotEmpty() && stepsTaken > 0) {
            persistRunSummary(
                command = currentCmd,
                status = "stopped",
                stepCount = stepsTaken,
                modelUsed = lastStep?.modelUsed.orEmpty(),
                summary = lastStep?.thought ?: "Stopped by user after $stepsTaken step(s)."
            )
        }
    }

    fun clearHistory() {
        _stepLogs.value = emptyList()
        _lastVisionPlan.value = null
        _errorMessage.value = null
        if (_loopPhase.value == LoopPhase.COMPLETED ||
            _loopPhase.value == LoopPhase.ERROR ||
            _loopPhase.value == LoopPhase.STOPPED
        ) {
            _loopPhase.value = LoopPhase.IDLE
            _statusMessage.value = "Ready for a voice or text command."
        }
    }

    private fun launchLoop(command: String, dryRunAnalyzeOnly: Boolean) {
        activeJob?.cancel()
        activeJob = viewModelScope.launch {
            _errorMessage.value = null
            _stepLogs.value = emptyList()
            val historyEntries = mutableListOf<String>()
            val iterations = if (dryRunAnalyzeOnly) 1 else _maxSteps.value
            var lastModel = ""
            var lastThought = ""

            try {
                for (step in 1..iterations) {
                    val captureService = ScreenCaptureService.instance
                        ?: throw IllegalStateException("ScreenCaptureService is not active. Grant screen capture access.")

                    _loopPhase.value = LoopPhase.OBSERVING
                    _statusMessage.value = "Step $step/$iterations · Capturing screen…"

                    val rawBitmap = withContext(Dispatchers.IO) {
                        captureService.captureScreenshot()
                    }
                    val scaledBitmap = rawBitmap?.let { bmp ->
                        withContext(Dispatchers.Default) {
                            captureService.scaleForVision(bmp, maxDimension = 1024)
                        }
                    }

                    val screenW = captureService.screenWidth
                    val screenH = captureService.screenHeight

                    _loopPhase.value = LoopPhase.THINKING
                    _statusMessage.value = "Step $step/$iterations · Gemini Vision analyzing (${screenW}x${screenH})…"

                    val plan = brain.think(
                        command = command,
                        screenshot = scaledBitmap,
                        screenWidth = screenW,
                        screenHeight = screenH,
                        stepNumber = step,
                        previousHistory = historyEntries
                    )
                    _lastVisionPlan.value = plan
                    lastModel = plan.modelUsed
                    lastThought = plan.thought

                    val stepLog = AgentStepLog(
                        stepNumber = step,
                        thought = plan.thought,
                        actions = plan.actions,
                        modelUsed = plan.modelUsed,
                        latencyMs = plan.latencyMs,
                        previewBitmap = ScreenCaptureService.latestPreviewFlow.value,
                        screenWidth = screenW,
                        screenHeight = screenH
                    )
                    _stepLogs.value = _stepLogs.value + stepLog

                    if (dryRunAnalyzeOnly) {
                        _loopPhase.value = LoopPhase.COMPLETED
                        _statusMessage.value = "Screen analyzed in ${plan.latencyMs}ms (${plan.modelUsed})."
                        return@launch
                    }

                    val accessibility = AiAgentService.instance
                        ?: throw IllegalStateException("AiAgentService disconnected. Re-enable Accessibility Service.")

                    _loopPhase.value = LoopPhase.ACTING
                    var finished = false
                    for (action in plan.actions) {
                        if (action.type == ActionType.DONE) {
                            finished = true
                            break
                        }
                        _statusMessage.value = "Step $step · Executing ${action.formatSignature()}"
                        executeAction(action, accessibility)
                        historyEntries.add("Step $step: ${action.formatSignature()} — ${action.description}")
                        delay(750L)
                    }

                    if (finished) {
                        _loopPhase.value = LoopPhase.COMPLETED
                        _statusMessage.value = "Task completed in $step step(s)."
                        persistRunSummary(
                            command = command,
                            status = "completed",
                            stepCount = step,
                            modelUsed = lastModel,
                            summary = lastThought
                        )
                        return@launch
                    }

                    delay(1400L)
                }

                _loopPhase.value = LoopPhase.COMPLETED
                _statusMessage.value = "Reached step limit ($iterations). Task paused."
                persistRunSummary(
                    command = command,
                    status = "completed",
                    stepCount = iterations,
                    modelUsed = lastModel,
                    summary = lastThought.ifBlank { "Completed $iterations step(s)." }
                )
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "Gemini Vision timed out after fallback", e)
                _loopPhase.value = LoopPhase.ERROR
                val msg = "Gemini Vision timed out. Check network connection and try again."
                _errorMessage.value = msg
                _statusMessage.value = "Vision request timed out."
                if (!dryRunAnalyzeOnly) {
                    persistRunSummary(command, "error", _stepLogs.value.size, lastModel, msg)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Agent loop error", e)
                _loopPhase.value = LoopPhase.ERROR
                val msg = e.localizedMessage ?: "Agent execution failed."
                _errorMessage.value = msg
                _statusMessage.value = "Error during agent execution."
                if (!dryRunAnalyzeOnly) {
                    persistRunSummary(command, "error", _stepLogs.value.size, lastModel, msg)
                }
            }
        }
    }

    private fun persistRunSummary(
        command: String,
        status: String,
        stepCount: Int,
        modelUsed: String,
        summary: String
    ) {
        viewModelScope.launch {
            repository.saveRunRecord(
                userId = currentUserId,
                command = command,
                status = status,
                stepCount = stepCount,
                modelUsed = modelUsed,
                summary = summary
            )
        }
    }

    private suspend fun executeAction(action: AgentAction, service: AiAgentService) {
        when (action.type) {
            ActionType.TAP -> service.tap(action.x, action.y)
            ActionType.SWIPE -> service.swipe(
                action.x1,
                action.y1,
                action.x2,
                action.y2,
                action.durationMs
            )
            ActionType.SCROLL_DOWN -> service.scrollDown()
            ActionType.SCROLL_UP -> service.scrollUp()
            ActionType.TYPE -> service.typeText(action.text)
            ActionType.BACK -> service.pressBack()
            ActionType.HOME -> service.goHome()
            ActionType.OPEN_APP -> service.openApp(action.app)
            ActionType.WAIT -> delay(action.durationMs.coerceIn(250L, 4000L))
            ActionType.DONE -> Unit
        }
    }
}
