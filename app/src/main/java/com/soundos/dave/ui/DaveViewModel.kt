package com.soundos.dave.ui

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.soundos.dave.audio.DaveEventBus
import com.soundos.dave.audio.DaveListeningService
import com.soundos.dave.audio.ServiceCommandEvent
import com.soundos.dave.audio.WakeWordDetector
import com.soundos.dave.executor.ExecutionResult
import com.soundos.dave.executor.PermissionType
import com.soundos.dave.pipeline.CommandPipeline
import com.soundos.dave.stt.SttEngine
import com.soundos.dave.stt.SttErrorReason
import com.soundos.dave.stt.SttMode
import com.soundos.dave.stt.SttOutcome
import com.soundos.dave.tts.TtsSpeaker
import com.soundos.dave.ui.dave.DaveStateMachine
import com.soundos.dave.ui.onboarding.PermissionStatusState
import com.soundos.dave.ui.overlay.DaveOverlayService
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class AssistantStatus {
    IDLE,
    LISTENING,
    THINKING,
    SPEAKING,
    ERROR,
    NEEDS_PERMISSION
}

data class CommandHistoryEntry(
    val inputText: String,
    val intent: String,
    val responseMessage: String,
    val success: Boolean
)

data class PendingConfirmation(
    val prompt: String,
    val lang: String
)

data class DaveUiState(
    val status: AssistantStatus = AssistantStatus.IDLE,
    val statusMessage: String = "",
    val speechBubbleText: String = "Hi, I'm Dave!\nHow can I help?",
    val languageHint: String = "ar-EG",
    val sttMode: SttMode = SttMode.AUTO,
    val onDeviceSttSupported: Boolean = false,
    val backgroundListening: Boolean = false,
    val floatingOverlayEnabled: Boolean = false,
    val showOnboarding: Boolean = false,
    val permissions: PermissionStatusState = PermissionStatusState(),
    val pendingConfirmation: PendingConfirmation? = null,
    val missingPermission: PermissionType? = null,
    val requestSystemVoicePrompt: Boolean = false,
    val history: List<CommandHistoryEntry> = emptyList()
)

class DaveViewModel(
    private val pipeline: CommandPipeline,
    private val sttEngine: SttEngine,
    private val ttsSpeaker: TtsSpeaker,
    private val savedStateHandle: SavedStateHandle
) : ViewModel() {

    val daveStateMachine = DaveStateMachine(System.nanoTime() / 1_000_000_000.0)
    val isSpeaking: StateFlow<Boolean> = ttsSpeaker.isSpeaking
    val mouthLevel: StateFlow<Float> = ttsSpeaker.mouthLevel

    private val _uiState = MutableStateFlow(
        DaveUiState(
            languageHint = savedStateHandle.get<String>(KEY_LANG_HINT) ?: "ar-EG",
            onDeviceSttSupported = sttEngine.isOnDeviceSupported()
        )
    )
    val uiState: StateFlow<DaveUiState> = _uiState.asStateFlow()

    private var confirmationDeferred: CompletableDeferred<Boolean>? = null
    private var clickLineIndex = 0
    private val clickLines = listOf("Hi!", "Need something?", "I'm listening!", "Beep. Boop!")

    init {
        viewModelScope.launch {
            ttsSpeaker.isSpeaking.collect { speaking ->
                DaveListeningService.isListeningPaused = speaking
            }
        }
        viewModelScope.launch {
            DaveEventBus.events.collect { event ->
                when (event) {
                    ServiceCommandEvent.SpeechEnergyDetected -> handleWakeWordTriggered()
                    ServiceCommandEvent.OverlayTapped -> startVoiceCommand()
                    is ServiceCommandEvent.OverlayTextSubmitted -> submitTextCommand(event.text)
                }
            }
        }
    }

    fun updatePermissions(status: PermissionStatusState) {
        _uiState.update { it.copy(permissions = status) }
    }

    fun clearMissingPermission() {
        _uiState.update { it.copy(missingPermission = null) }
    }

    fun clearSystemVoicePrompt() {
        _uiState.update { it.copy(requestSystemVoicePrompt = false) }
    }

    fun showDiagnosticMessage(msg: String) {
        _uiState.update {
            it.copy(
                status = AssistantStatus.ERROR,
                statusMessage = msg,
                speechBubbleText = msg.take(180),
                history = listOf(CommandHistoryEntry("CrashLog", "diagnostic", msg, false)) + it.history
            )
        }
    }

    fun setShowOnboarding(show: Boolean) {
        _uiState.update { it.copy(showOnboarding = show) }
    }

    fun toggleLanguage() {
        val next = if (_uiState.value.languageHint.startsWith("ar")) "en-US" else "ar-EG"
        savedStateHandle[KEY_LANG_HINT] = next
        _uiState.update {
            it.copy(
                languageHint = next,
                speechBubbleText = if (next.startsWith("ar")) "أهلاً، أنا ديف!\nأقدر أساعدك إزاي؟" else "Hi, I'm Dave!\nHow can I help?"
            )
        }
    }

    fun toggleOfflineStt() {
        val next = if (_uiState.value.sttMode == SttMode.ON_DEVICE_OFFLINE) SttMode.AUTO else SttMode.ON_DEVICE_OFFLINE
        _uiState.update { it.copy(sttMode = next) }
    }

    fun setBackgroundListening(enabled: Boolean) {
        _uiState.update { it.copy(backgroundListening = enabled) }
    }

    fun setFloatingOverlayEnabled(enabled: Boolean) {
        if (enabled && !_uiState.value.permissions.overlayGranted) {
            _uiState.update {
                it.copy(
                    status = AssistantStatus.NEEDS_PERMISSION,
                    missingPermission = PermissionType.SYSTEM_ALERT_WINDOW
                )
            }
            return
        }
        _uiState.update { it.copy(floatingOverlayEnabled = enabled) }
    }

    fun onTapDaveCharacter() {
        if (_uiState.value.permissions.micGranted) {
            startVoiceCommand()
        } else {
            val line = clickLines[clickLineIndex % clickLines.size]
            clickLineIndex++
            _uiState.update { it.copy(speechBubbleText = line) }
            ttsSpeaker.speak(line, "en")
        }
    }

    fun submitTextCommand(rawText: String) {
        val text = rawText.trim()
        if (text.isEmpty()) return
        runCommandText(text, confidence = 1.0)
    }

    private fun handleWakeWordTriggered() {
        if (_uiState.value.status == AssistantStatus.LISTENING || _uiState.value.isWakeCaptureBusy()) return
        startVoiceCommand(fromWakeWord = true)
    }

    private fun DaveUiState.isWakeCaptureBusy(): Boolean =
        status == AssistantStatus.THINKING || isSpeaking.value

    fun startVoiceCommand(fromWakeWord: Boolean = false) {
        if (!_uiState.value.permissions.micGranted) {
            _uiState.update {
                it.copy(
                    status = AssistantStatus.NEEDS_PERMISSION,
                    missingPermission = PermissionType.RECORD_AUDIO
                )
            }
            return
        }
        viewModelScope.launch {
            DaveListeningService.isListeningPaused = true
            val now = System.nanoTime() / 1_000_000_000.0
            daveStateMachine.onWake(now)
            DaveOverlayService.sharedStateMachine.onWake(now)
            _uiState.update {
                it.copy(
                    status = AssistantStatus.LISTENING,
                    missingPermission = null,
                    speechBubbleText = if (it.languageHint.startsWith("ar")) "بسمعك..." else "Listening..."
                )
            }

            try {
                when (val outcome = sttEngine.recognizeOnce(_uiState.value.languageHint, _uiState.value.sttMode)) {
                    is SttOutcome.Recognized -> {
                        val wake = WakeWordDetector.detect(outcome.text)
                        val commandText = if (fromWakeWord) {
                            if (!wake.detected) {
                                daveStateMachine.onDone(true, System.nanoTime() / 1_000_000_000.0)
                                _uiState.update { it.copy(status = AssistantStatus.IDLE) }
                                return@launch
                            }
                            wake.trailingCommand.ifEmpty {
                                // User said just "يا ديف" / "Hey Dave": immediately listen for follow-up command
                                _uiState.update {
                                    it.copy(speechBubbleText = if (it.languageHint.startsWith("ar")) "أيوة، اتفضل؟" else "Yes, I'm listening!")
                                }
                                when (val followUp = sttEngine.recognizeOnce(_uiState.value.languageHint, _uiState.value.sttMode)) {
                                    is SttOutcome.Recognized -> followUp.text
                                    is SttOutcome.Error -> {
                                        handleSttError(followUp.message)
                                        return@launch
                                    }
                                }
                            }
                        } else {
                            if (wake.detected && wake.trailingCommand.isNotEmpty()) wake.trailingCommand else outcome.text
                        }
                        runCommandText(commandText, outcome.confidence, outcome.lang)
                    }
                    is SttOutcome.Error -> {
                        if (!fromWakeWord && outcome.reason == SttErrorReason.RECOGNIZER_UNAVAILABLE) {
                            _uiState.update { it.copy(requestSystemVoicePrompt = true) }
                        } else {
                            handleSttError(outcome.message)
                        }
                    }
                }
            } catch (t: Throwable) {
                handleSttError("Voice error: ${t.message ?: t::class.simpleName}")
            } finally {
                DaveListeningService.isListeningPaused = false
            }
        }
    }

    private fun handleSttError(message: String) {
        val now = System.nanoTime() / 1_000_000_000.0
        daveStateMachine.onDone(false, now)
        DaveOverlayService.sharedStateMachine.onDone(false, now)
        _uiState.update {
            it.copy(
                status = AssistantStatus.ERROR,
                statusMessage = message,
                speechBubbleText = message
            )
        }
    }

    fun respondToConfirmation(approved: Boolean) {
        confirmationDeferred?.complete(approved)
        confirmationDeferred = null
        _uiState.update { it.copy(pendingConfirmation = null) }
    }

    private fun runCommandText(text: String, confidence: Double, langHint: String? = null) {
        viewModelScope.launch {
            try {
                val now = System.nanoTime() / 1_000_000_000.0
                daveStateMachine.onHeard(text, now)
                DaveOverlayService.sharedStateMachine.onHeard(text, now)
                _uiState.update {
                    it.copy(
                        status = AssistantStatus.THINKING,
                        missingPermission = null,
                        speechBubbleText = text
                    )
                }

                val results = pipeline.processText(
                    text = text,
                    langHint = langHint,
                    confidence = confidence,
                    confirmDangerous = { prompt, lang ->
                        val deferred = CompletableDeferred<Boolean>()
                        confirmationDeferred = deferred
                        _uiState.update { it.copy(pendingConfirmation = PendingConfirmation(prompt, lang), speechBubbleText = prompt) }
                        ttsSpeaker.speak(prompt, lang)
                        deferred.await()
                    }
                )

                val allOk = results.all { it.execution.success }
                val combinedMessage = results.joinToString(" • ") { it.execution.message }
                val firstNeedsPerm = results.mapNotNull { it.execution as? ExecutionResult.NeedsPermission }.firstOrNull()
                val speakLang = results.lastOrNull()?.parsed?.lang ?: "en"

                val doneNow = System.nanoTime() / 1_000_000_000.0
                daveStateMachine.onDone(allOk, doneNow)
                DaveOverlayService.sharedStateMachine.onDone(allOk, doneNow)

                val newEntries = results.map {
                    CommandHistoryEntry(
                        inputText = it.parsed.rawText,
                        intent = it.parsed.intent,
                        responseMessage = it.execution.message,
                        success = it.execution.success
                    )
                }

                _uiState.update { state ->
                    state.copy(
                        status = when {
                            firstNeedsPerm != null -> AssistantStatus.NEEDS_PERMISSION
                            allOk -> AssistantStatus.SPEAKING
                            else -> AssistantStatus.ERROR
                        },
                        statusMessage = combinedMessage,
                        speechBubbleText = combinedMessage,
                        missingPermission = firstNeedsPerm?.permission,
                        history = (newEntries + state.history).take(30)
                    )
                }

                ttsSpeaker.speak(pipeline.stripSpeakableTags(combinedMessage), speakLang)
            } catch (t: Throwable) {
                handleSttError("Command error: ${t.message ?: t::class.simpleName}")
            }
        }
    }

    override fun onCleared() {
        ttsSpeaker.shutdown()
        super.onCleared()
    }

    companion object {
        private const val KEY_LANG_HINT = "lang_hint"
    }
}
