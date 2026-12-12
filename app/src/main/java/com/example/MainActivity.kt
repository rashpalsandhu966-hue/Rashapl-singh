package com.example

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import androidx.credentials.CredentialManager
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.agent.AgentUiEvent
import com.example.agent.AgentViewModel
import com.example.agent.ScreenCaptureService
import com.example.auth.AuthScreen
import com.example.auth.signOut
import com.example.data.VisionPilotRepository
import com.example.firebase.configureAppCheck
import com.example.ui.VisionPilotApp
import com.example.ui.theme.VisionPilotTheme
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore

class MainActivity : ComponentActivity() {

    private var activeAgentViewModel: AgentViewModel? = null
    private var speechRecognizer: SpeechRecognizer? = null

    private lateinit var permissionLauncher: ActivityResultLauncher<Array<String>>
    private lateinit var mediaProjectionLauncher: ActivityResultLauncher<Intent>

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // STEP 1: Configure Firebase App Check with launch intent before UI or ViewModel creation
        configureAppCheck(this, intent)

        enableEdgeToEdge()

        permissionLauncher = registerForActivityResult(
            ActivityResultContracts.RequestMultiplePermissions()
        ) {
            refreshPermissionState()
        }

        mediaProjectionLauncher = registerForActivityResult(
            ActivityResultContracts.StartActivityForResult()
        ) { result ->
            if (result.resultCode == RESULT_OK && result.data != null) {
                val serviceIntent = Intent(this, ScreenCaptureService::class.java).apply {
                    putExtra(ScreenCaptureService.EXTRA_RESULT_CODE, result.resultCode)
                    putExtra(ScreenCaptureService.EXTRA_DATA, result.data)
                }
                ContextCompat.startForegroundService(this, serviceIntent)
                activeAgentViewModel?.onScreenCapturePermissionResult(granted = true)
            } else {
                activeAgentViewModel?.onScreenCapturePermissionResult(granted = false)
            }
        }

        initSpeechRecognizer()

        setContent {
            VisionPilotTheme {
                AppContent(
                    onRegisterActiveViewModel = { vm ->
                        activeAgentViewModel = vm
                        refreshPermissionState()
                    },
                    onOpenAccessibilitySettings = ::openAccessibilitySettings,
                    onRequestScreenCapture = ::launchScreenCaptureConsent,
                    onRequestPermissions = ::requestRequiredRuntimePermissions,
                    onStartVoiceCommand = ::startVoiceCapture
                )
            }
        }
    }

    @Composable
    private fun AppContent(
        onRegisterActiveViewModel: (AgentViewModel?) -> Unit,
        onOpenAccessibilitySettings: () -> Unit,
        onRequestScreenCapture: () -> Unit,
        onRequestPermissions: () -> Unit,
        onStartVoiceCommand: () -> Unit
    ) {
        var currentUser by remember { mutableStateOf(Firebase.auth.currentUser) }
        DisposableEffect(Unit) {
            val listener = FirebaseAuth.AuthStateListener { auth ->
                currentUser = auth.currentUser
            }
            Firebase.auth.addAuthStateListener(listener)
            onDispose { Firebase.auth.removeAuthStateListener(listener) }
        }

        val user = currentUser
        if (user == null) {
            DisposableEffect(Unit) {
                onRegisterActiveViewModel(null)
                onDispose { }
            }
            AuthScreen(
                onAuthSuccess = { currentUser = Firebase.auth.currentUser }
            )
        } else {
            val uid = user.uid
            key(uid) {
                val viewModel: AgentViewModel = viewModel(
                    key = uid,
                    factory = viewModelFactory {
                        initializer {
                            val app = checkNotNull(this[APPLICATION_KEY]) {
                                "APPLICATION_KEY missing from CreationExtras"
                            }
                            val db = FirebaseFirestore.getInstance(
                                app.getString(R.string.firestore_database_id)
                            )
                            AgentViewModel(
                                repository = VisionPilotRepository(db),
                                currentUserId = uid
                            )
                        }
                    }
                )

                val credentialManager = remember { CredentialManager.create(this@MainActivity) }
                val signOutScope = rememberCoroutineScope()

                DisposableEffect(viewModel) {
                    onRegisterActiveViewModel(viewModel)
                    onDispose { onRegisterActiveViewModel(null) }
                }

                LaunchedEffect(viewModel) {
                    viewModel.events.collect { event ->
                        when (event) {
                            AgentUiEvent.RequestScreenCapture -> onRequestScreenCapture()
                            AgentUiEvent.OpenAccessibilitySettings -> onOpenAccessibilitySettings()
                            is AgentUiEvent.ShowMessage -> Toast.makeText(
                                this@MainActivity,
                                event.message,
                                Toast.LENGTH_SHORT
                            ).show()
                        }
                    }
                }

                VisionPilotApp(
                    viewModel = viewModel,
                    userEmail = user.email.orEmpty(),
                    onOpenAccessibilitySettings = onOpenAccessibilitySettings,
                    onRequestScreenCapture = onRequestScreenCapture,
                    onRequestPermissions = onRequestPermissions,
                    onStartVoiceCommand = onStartVoiceCommand,
                    onSignOut = {
                        viewModel.stopAgentLoop()
                        signOut(
                            credentialManager = credentialManager,
                            scope = signOutScope
                        )
                    }
                )
            }
        }
    }

    override fun onResume() {
        super.onResume()
        refreshPermissionState()
    }

    private fun initSpeechRecognizer() {
        if (!SpeechRecognizer.isRecognitionAvailable(this)) return
        speechRecognizer = SpeechRecognizer.createSpeechRecognizer(this).apply {
            setRecognitionListener(object : RecognitionListener {
                override fun onReadyForSpeech(params: Bundle?) {
                    activeAgentViewModel?.onVoiceListeningStarted()
                }

                override fun onResults(results: Bundle?) {
                    val spoken = results
                        ?.getStringArrayList(RecognizerIntent.EXTRA_RESULTS)
                        ?.firstOrNull()
                    if (!spoken.isNullOrBlank()) {
                        activeAgentViewModel?.onVoiceRecognized(spoken)
                    } else {
                        activeAgentViewModel?.onVoiceError("No speech recognized. Try again.")
                    }
                }

                override fun onError(error: Int) {
                    activeAgentViewModel?.onVoiceError(
                        "Voice recognition didn't catch that (code $error). Try again."
                    )
                }

                override fun onBeginningOfSpeech() {}
                override fun onRmsChanged(rmsdB: Float) {}
                override fun onBufferReceived(buffer: ByteArray?) {}
                override fun onEndOfSpeech() {}
                override fun onPartialResults(partialResults: Bundle?) {}
                override fun onEvent(eventType: Int, params: Bundle?) {}
            })
        }
    }

    private fun refreshPermissionState() {
        val micGranted = ContextCompat.checkSelfPermission(
            this,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED

        val notifGranted = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                this,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }

        activeAgentViewModel?.updatePermissions(
            micGranted = micGranted,
            notificationGranted = notifGranted
        )
    }

    private fun requestRequiredRuntimePermissions() {
        val missing = mutableListOf<String>()
        if (ContextCompat.checkSelfPermission(
                this,
                Manifest.permission.RECORD_AUDIO
            ) != PackageManager.PERMISSION_GRANTED
        ) {
            missing.add(Manifest.permission.RECORD_AUDIO)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(
                this,
                Manifest.permission.POST_NOTIFICATIONS
            ) != PackageManager.PERMISSION_GRANTED
        ) {
            missing.add(Manifest.permission.POST_NOTIFICATIONS)
        }
        if (missing.isNotEmpty()) {
            permissionLauncher.launch(missing.toTypedArray())
        } else {
            Toast.makeText(this, "Microphone & notifications already granted.", Toast.LENGTH_SHORT).show()
        }
    }

    private fun startVoiceCapture() {
        val vm = activeAgentViewModel ?: return
        if (ContextCompat.checkSelfPermission(
                this,
                Manifest.permission.RECORD_AUDIO
            ) != PackageManager.PERMISSION_GRANTED
        ) {
            requestRequiredRuntimePermissions()
            return
        }

        val recognizer = speechRecognizer
        if (recognizer == null) {
            Toast.makeText(
                this,
                "Speech recognition unavailable on this device. Type a command instead.",
                Toast.LENGTH_LONG
            ).show()
            return
        }

        val localeCode = vm.voiceLocale.value.code
        val speechIntent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, localeCode)
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, false)
        }
        vm.onVoiceListeningStarted()
        recognizer.startListening(speechIntent)
    }

    private fun launchScreenCaptureConsent() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(
                this,
                Manifest.permission.POST_NOTIFICATIONS
            ) != PackageManager.PERMISSION_GRANTED
        ) {
            permissionLauncher.launch(arrayOf(Manifest.permission.POST_NOTIFICATIONS))
        }
        val projectionManager =
            getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
        mediaProjectionLauncher.launch(projectionManager.createScreenCaptureIntent())
    }

    private fun openAccessibilitySettings() {
        startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
        Toast.makeText(
            this,
            "Enable VisionPilot AI Agent in Accessibility Settings",
            Toast.LENGTH_LONG
        ).show()
    }

    override fun onDestroy() {
        activeAgentViewModel = null
        speechRecognizer?.destroy()
        speechRecognizer = null
        super.onDestroy()
    }
}
