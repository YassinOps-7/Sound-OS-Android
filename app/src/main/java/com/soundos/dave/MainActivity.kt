package com.soundos.dave

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.speech.RecognizerIntent
import android.widget.ScrollView
import android.widget.TextView
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.core.content.ContextCompat
import androidx.lifecycle.viewmodel.compose.viewModel
import com.soundos.dave.accessibility.DaveAccessibilityService
import com.soundos.dave.audio.DaveListeningService
import com.soundos.dave.executor.PermissionType
import com.soundos.dave.ui.DaveViewModel
import com.soundos.dave.ui.MainScreen
import com.soundos.dave.ui.onboarding.PermissionOnboardingScreen
import com.soundos.dave.ui.onboarding.PermissionStatusState
import com.soundos.dave.ui.overlay.DaveOverlayService
import com.soundos.dave.ui.theme.SoundOSDaveTheme
import kotlinx.coroutines.flow.MutableStateFlow
import java.io.File

class MainActivity : ComponentActivity() {

    private lateinit var container: AppContainer
    private val resumeTick = MutableStateFlow(0)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        try {
            container = AppContainer(applicationContext)
            container.refreshInstalledAppsAsync()

            val crashFile = File(filesDir, DaveApplication.CRASH_LOG_FILE)
            val previousCrash = if (crashFile.exists()) {
                runCatching { crashFile.readText() }.getOrNull().also { runCatching { crashFile.delete() } }
            } else null

            setContent {
                SoundOSDaveTheme(dynamicColor = false) {
                    val vm: DaveViewModel = viewModel(factory = container.createViewModelFactory())
                    val uiState by vm.uiState.collectAsState()
                    val isSpeaking by vm.isSpeaking.collectAsState()
                    val mouthLevel by vm.mouthLevel.collectAsState()
                    val currentResumeTick by resumeTick.collectAsState()

                    val refreshPermissions: () -> Unit = {
                        vm.updatePermissions(readPermissionState())
                        container.refreshInstalledAppsAsync()
                    }

                    val micLauncher = rememberLauncherForActivityResult(
                        ActivityResultContracts.RequestPermission()
                    ) { refreshPermissions() }

                    val notifLauncher = rememberLauncherForActivityResult(
                        ActivityResultContracts.RequestPermission()
                    ) { refreshPermissions() }

                    val systemVoiceLauncher = rememberLauncherForActivityResult(
                        ActivityResultContracts.StartActivityForResult()
                    ) { result ->
                        if (result.resultCode == Activity.RESULT_OK) {
                            val spoken = result.data
                                ?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)
                                ?.firstOrNull()
                            if (!spoken.isNullOrBlank()) {
                                vm.submitTextCommand(spoken)
                            }
                        }
                    }

                    LaunchedEffect(previousCrash) {
                        if (!previousCrash.isNullOrBlank()) {
                            vm.showDiagnosticMessage(previousCrash.take(500))
                        }
                    }

                    LaunchedEffect(currentResumeTick) {
                        refreshPermissions()
                        vm.clearMissingPermission()
                    }

                    LaunchedEffect(uiState.requestSystemVoicePrompt) {
                        if (uiState.requestSystemVoicePrompt) {
                            vm.clearSystemVoicePrompt()
                            runCatching {
                                val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                                    putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                                    putExtra(RecognizerIntent.EXTRA_LANGUAGE, uiState.languageHint)
                                    putExtra(RecognizerIntent.EXTRA_PROMPT, getString(R.string.state_listening))
                                }
                                systemVoiceLauncher.launch(intent)
                            }
                        }
                    }

                    LaunchedEffect(uiState.missingPermission) {
                        when (uiState.missingPermission) {
                            PermissionType.RECORD_AUDIO -> {
                                micLauncher.launch(Manifest.permission.RECORD_AUDIO)
                                vm.clearMissingPermission()
                            }
                            PermissionType.WRITE_SETTINGS -> {
                                openWriteSettings()
                                vm.clearMissingPermission()
                            }
                            PermissionType.POST_NOTIFICATIONS -> {
                                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                    notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                }
                                vm.clearMissingPermission()
                            }
                            PermissionType.ACCESSIBILITY_SERVICE -> {
                                openAccessibilitySettings()
                                vm.clearMissingPermission()
                            }
                            PermissionType.SYSTEM_ALERT_WINDOW -> {
                                openOverlaySettings()
                                vm.clearMissingPermission()
                            }
                            null -> Unit
                        }
                    }

                    if (uiState.showOnboarding) {
                        PermissionOnboardingScreen(
                            status = uiState.permissions,
                            onRequestMic = { micLauncher.launch(Manifest.permission.RECORD_AUDIO) },
                            onRequestNotifications = {
                                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                    notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                }
                            },
                            onRequestWriteSettings = { openWriteSettings() },
                            onOpenAccessibilitySettings = { openAccessibilitySettings() },
                            onRequestOverlayPermission = { openOverlaySettings() },
                            onContinue = {
                                refreshPermissions()
                                vm.setShowOnboarding(false)
                            }
                        )
                    } else {
                        MainScreen(
                            uiState = uiState,
                            daveStateMachine = vm.daveStateMachine,
                            isSpeaking = isSpeaking,
                            mouthLevel = mouthLevel,
                            onSubmitText = vm::submitTextCommand,
                            onTapSpeak = { vm.startVoiceCommand(fromWakeWord = false) },
                            onTapDave = vm::onTapDaveCharacter,
                            onToggleLanguage = vm::toggleLanguage,
                            onToggleOfflineStt = vm::toggleOfflineStt,
                            onToggleBackgroundService = { enable ->
                                if (enable) {
                                    if (!uiState.permissions.micGranted) {
                                        micLauncher.launch(Manifest.permission.RECORD_AUDIO)
                                    } else {
                                        DaveListeningService.start(this@MainActivity)
                                        vm.setBackgroundListening(true)
                                    }
                                } else {
                                    DaveListeningService.stop(this@MainActivity)
                                    vm.setBackgroundListening(false)
                                }
                            },
                            onToggleFloatingOverlay = { enable ->
                                if (enable) {
                                    if (Settings.canDrawOverlays(this@MainActivity)) {
                                        DaveOverlayService.start(this@MainActivity)
                                        vm.setFloatingOverlayEnabled(true)
                                    } else {
                                        openOverlaySettings()
                                    }
                                } else {
                                    DaveOverlayService.stop(this@MainActivity)
                                    vm.setFloatingOverlayEnabled(false)
                                }
                            },
                            onOpenPermissions = {
                                refreshPermissions()
                                vm.setShowOnboarding(true)
                            },
                            onConfirmDangerous = vm::respondToConfirmation
                        )
                    }
                }
            }
        } catch (t: Throwable) {
            showStartupErrorScreen(t)
        }
    }

    override fun onResume() {
        super.onResume()
        resumeTick.value += 1
    }

    private fun showStartupErrorScreen(t: Throwable) {
        val scroll = ScrollView(this)
        val tv = TextView(this).apply {
            setPadding(40, 80, 40, 40)
            text = "Sound-OS startup error:\n\n${t.stackTraceToString()}"
            textSize = 13f
        }
        scroll.addView(tv)
        setContentView(scroll)
    }

    private fun readPermissionState(): PermissionStatusState {
        val mic = ContextCompat.checkSelfPermission(
            this,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
        val notif = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                this,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
        val writeSettings = runCatching { Settings.System.canWrite(this) }.getOrDefault(false)
        val a11y = DaveAccessibilityService.isRunning()
        val overlay = runCatching { Settings.canDrawOverlays(this) }.getOrDefault(false)
        return PermissionStatusState(
            micGranted = mic,
            notificationsGranted = notif,
            writeSettingsGranted = writeSettings,
            accessibilityEnabled = a11y,
            overlayGranted = overlay
        )
    }

    private fun openWriteSettings() {
        runCatching {
            val intent = Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS).apply {
                data = Uri.parse("package:$packageName")
            }
            startActivity(intent)
        }
    }

    private fun openOverlaySettings() {
        runCatching {
            val intent = Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION).apply {
                data = Uri.parse("package:$packageName")
            }
            startActivity(intent)
        }
    }

    private fun openAccessibilitySettings() {
        runCatching {
            startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
        }
    }
}
