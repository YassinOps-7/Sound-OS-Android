package com.soundos.dave.tts

import android.content.Context
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Locale
import java.util.UUID

/**
 * Prevents Dave's microphone from feeding his own TTS output back into IntentParser.
 */
class EchoGuard {
    @Volatile
    private var lastSpoken: String = ""

    @Volatile
    var isSpeaking: Boolean = false

    fun recordSpoken(text: String) {
        lastSpoken = text.trim()
    }

    fun stripOwnSpeech(transcript: String): String {
        val clean = transcript.trim()
        val spoken = lastSpoken
        if (spoken.isEmpty() || clean.isEmpty()) return clean
        return if (clean.contains(spoken, ignoreCase = true)) {
            clean.replace(spoken, "", ignoreCase = true).trim()
        } else {
            clean
        }
    }
}

interface TtsSpeaker {
    val isSpeaking: StateFlow<Boolean>
    val mouthLevel: StateFlow<Float>
    fun speak(text: String, lang: String)
    fun shutdown()
}

class AndroidTtsManager(
    context: Context
) : TtsSpeaker {

    private val _isSpeaking = MutableStateFlow(false)
    override val isSpeaking: StateFlow<Boolean> = _isSpeaking.asStateFlow()

    private val _mouthLevel = MutableStateFlow(0f)
    override val mouthLevel: StateFlow<Float> = _mouthLevel.asStateFlow()

    val echoGuard = EchoGuard()

    @Volatile
    private var ready = false

    private var tts: TextToSpeech? = null

    init {
        runCatching {
            tts = TextToSpeech(context.applicationContext) { status ->
                ready = (status == TextToSpeech.SUCCESS)
            }.apply {
                setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                    override fun onStart(utteranceId: String?) {
                        echoGuard.isSpeaking = true
                        _isSpeaking.value = true
                        _mouthLevel.value = 0.7f
                    }

                    override fun onDone(utteranceId: String?) {
                        echoGuard.isSpeaking = false
                        _isSpeaking.value = false
                        _mouthLevel.value = 0f
                    }

                    @Deprecated("Deprecated in Java")
                    override fun onError(utteranceId: String?) {
                        echoGuard.isSpeaking = false
                        _isSpeaking.value = false
                        _mouthLevel.value = 0f
                    }

                    override fun onRangeStart(utteranceId: String?, start: Int, end: Int, frame: Int) {
                        val pulse = if ((start % 2) == 0) 0.85f else 0.45f
                        _mouthLevel.value = pulse
                    }
                })
            }
        }
    }

    override fun speak(text: String, lang: String) {
        if (!ready || text.isBlank()) return
        val engine = tts ?: return
        runCatching {
            val primaryLocale = if (lang == "ar") Locale("ar", "EG") else Locale.US
            val res = engine.setLanguage(primaryLocale)
            if (res == TextToSpeech.LANG_MISSING_DATA || res == TextToSpeech.LANG_NOT_SUPPORTED) {
                val fallback = if (lang == "ar") Locale("ar") else Locale.ENGLISH
                engine.setLanguage(fallback)
            }
            echoGuard.recordSpoken(text)
            engine.speak(text, TextToSpeech.QUEUE_FLUSH, null, UUID.randomUUID().toString())
        }
    }

    override fun shutdown() {
        runCatching { tts?.stop() }
        runCatching { tts?.shutdown() }
        tts = null
        ready = false
    }
}
