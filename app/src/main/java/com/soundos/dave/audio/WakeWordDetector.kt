package com.soundos.dave.audio

import com.soundos.dave.nlp.ArabicNormalizer
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow

data class WakeDetectionResult(
    val detected: Boolean,
    val trailingCommand: String
)

/**
 * Pure-Kotlin wake-word matcher ("يا ديف" / "Hey Dave" / "يا ساوند") + event bus
 * shared between DaveListeningService, DaveOverlayService, and DaveViewModel.
 */
object WakeWordDetector {

    private val wakePatterns = listOf(
        Regex("^\\s*(?:يا\\s+ديف|يا\\s+عم\\s+ديف|ياعم\\s+ديف|ديف|يا\\s+ساوند|ساوند)\\b[,،:\\s]*"),
        Regex("^\\s*(?:hey\\s+dave|ok\\s+dave|hi\\s+dave|dave|hey\\s+sound|ok\\s+sound)\\b[,:\\s]*", RegexOption.IGNORE_CASE)
    )

    private val inlineWakePatterns = listOf(
        Regex("\\b(?:يا\\s+ديف|يا\\s+عم\\s+ديف|يا\\s+ساوند|hey\\s+dave|ok\\s+dave|hey\\s+sound)\\b", RegexOption.IGNORE_CASE)
    )

    fun detect(rawTranscript: String?): WakeDetectionResult {
        if (rawTranscript.isNullOrBlank()) return WakeDetectionResult(false, "")
        val norm = ArabicNormalizer.normalize(rawTranscript)
        for (pat in wakePatterns) {
            val m = pat.find(norm)
            if (m != null) {
                val remainder = norm.substring(m.range.last + 1).trim()
                return WakeDetectionResult(true, remainder)
            }
        }
        for (pat in inlineWakePatterns) {
            if (pat.containsMatchIn(norm)) {
                val remainder = pat.replace(norm, " ").replace(Regex("\\s+"), " ").trim()
                return WakeDetectionResult(true, remainder)
            }
        }
        return WakeDetectionResult(false, norm)
    }
}

sealed class ServiceCommandEvent {
    data object SpeechEnergyDetected : ServiceCommandEvent()
    data object OverlayTapped : ServiceCommandEvent()
    data class OverlayTextSubmitted(val text: String) : ServiceCommandEvent()
}

object DaveEventBus {
    private val _events = MutableSharedFlow<ServiceCommandEvent>(extraBufferCapacity = 16)
    val events: SharedFlow<ServiceCommandEvent> = _events.asSharedFlow()

    fun emit(event: ServiceCommandEvent) {
        _events.tryEmit(event)
    }
}
