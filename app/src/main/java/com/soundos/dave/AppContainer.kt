package com.soundos.dave

import android.content.Context
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewmodel.CreationExtras
import com.soundos.dave.executor.AndroidAccessibilityController
import com.soundos.dave.executor.AndroidAppLauncher
import com.soundos.dave.executor.AndroidAudioController
import com.soundos.dave.executor.AndroidBrightnessController
import com.soundos.dave.executor.AndroidExecutor
import com.soundos.dave.executor.AndroidFileSandbox
import com.soundos.dave.executor.AndroidMediaLauncher
import com.soundos.dave.executor.AndroidMessageLauncher
import com.soundos.dave.executor.AndroidNetworkChecker
import com.soundos.dave.executor.AndroidWebLauncher
import com.soundos.dave.executor.InstalledAppRegistry
import com.soundos.dave.nlp.IntentRules
import com.soundos.dave.pipeline.CommandPipeline
import com.soundos.dave.safety.SafetyLayer
import com.soundos.dave.stt.AndroidSpeechSttEngine
import com.soundos.dave.tts.AndroidTtsManager
import com.soundos.dave.ui.DaveViewModel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class AppContainer(context: Context) {
    private val appContext = context.applicationContext
    private val ioScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    val appRegistry = InstalledAppRegistry(appContext)

    private val safetyLayer = SafetyLayer(
        dynamicAllowedAppsProvider = { appRegistry.dynamicAliases().keys }
    )

    private val executor = AndroidExecutor(
        audio = AndroidAudioController(appContext),
        brightness = AndroidBrightnessController(appContext),
        appLauncher = AndroidAppLauncher(appContext, appRegistry),
        webLauncher = AndroidWebLauncher(appContext),
        mediaLauncher = AndroidMediaLauncher(appContext),
        fileSandbox = AndroidFileSandbox(appContext),
        messageLauncher = AndroidMessageLauncher(appContext),
        accessibility = AndroidAccessibilityController(),
        networkChecker = AndroidNetworkChecker(appContext)
    )

    val pipeline = CommandPipeline(
        safetyLayer = safetyLayer,
        executor = executor,
        ensureReady = {
            if (IntentRules.dynamicApps.isEmpty()) {
                runCatching {
                    val discovered = appRegistry.refresh()
                    IntentRules.setDynamicApps(discovered)
                }
            }
        }
    )
    val sttEngine = AndroidSpeechSttEngine(appContext)

    fun refreshInstalledAppsAsync() {
        ioScope.launch {
            runCatching {
                val discovered = appRegistry.refresh()
                IntentRules.setDynamicApps(discovered)
            }
        }
    }

    fun createViewModelFactory(): ViewModelProvider.Factory = object : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>, extras: CreationExtras): T {
            val savedStateHandle = runCatching { extras.createSavedStateHandle() }
                .getOrElse { SavedStateHandle() }
            val tts = AndroidTtsManager(appContext)
            return DaveViewModel(
                pipeline = pipeline,
                sttEngine = sttEngine,
                ttsSpeaker = tts,
                savedStateHandle = savedStateHandle
            ) as T
        }
    }
}
