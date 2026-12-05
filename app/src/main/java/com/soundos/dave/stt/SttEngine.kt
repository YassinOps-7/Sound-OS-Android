package com.soundos.dave.stt

import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlin.coroutines.resume

enum class SttMode {
    AUTO,
    ON_DEVICE_OFFLINE,
    ONLINE_PREFERRED
}

sealed class SttOutcome {
    data class Recognized(
        val text: String,
        val lang: String,
        val confidence: Double,
        val usedOfflineEngine: Boolean = false
    ) : SttOutcome()

    data class Error(
        val reason: SttErrorReason,
        val message: String
    ) : SttOutcome()
}

enum class SttErrorReason {
    PERMISSION_DENIED,
    MIC_BUSY,
    OFFLINE_OR_NO_MODEL,
    RECOGNIZER_UNAVAILABLE,
    NO_MATCH,
    CANCELLED
}

interface SttEngine {
    fun isOnDeviceSupported(): Boolean = false
    suspend fun recognizeOnce(langHint: String = "ar-EG", mode: SttMode = SttMode.AUTO): SttOutcome
}

class AndroidSpeechSttEngine(
    private val context: Context
) : SttEngine {

    override fun isOnDeviceSupported(): Boolean =
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
            runCatching { SpeechRecognizer.isOnDeviceRecognitionAvailable(context) }.getOrDefault(false)

    override suspend fun recognizeOnce(langHint: String, mode: SttMode): SttOutcome = withContext(Dispatchers.Main) {
        val isAr = langHint.startsWith("ar")
        val useOnDevice = mode == SttMode.ON_DEVICE_OFFLINE && isOnDeviceSupported()
        val available = useOnDevice || runCatching { SpeechRecognizer.isRecognitionAvailable(context) }.getOrDefault(false)
        if (!available) {
            return@withContext SttOutcome.Error(
                SttErrorReason.RECOGNIZER_UNAVAILABLE,
                if (isAr) "محرك التعرف على الصوت غير متاح على الجهاز." else "Speech recognition is unavailable on this device."
            )
        }

        suspendCancellableCoroutine<SttOutcome> { cont ->
            val recognizer = runCatching {
                if (useOnDevice && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    SpeechRecognizer.createOnDeviceSpeechRecognizer(context)
                } else {
                    SpeechRecognizer.createSpeechRecognizer(context)
                }
            }.getOrNull()

            if (recognizer == null) {
                if (cont.isActive) {
                    cont.resume(
                        SttOutcome.Error(
                            SttErrorReason.RECOGNIZER_UNAVAILABLE,
                            if (isAr) "تعذر تشغيل محرك التعرف على الصوت." else "Failed to initialize SpeechRecognizer."
                        )
                    )
                }
                return@suspendCancellableCoroutine
            }

            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE, langHint)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, langHint)
                putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
                putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, false)
                if (mode == SttMode.ON_DEVICE_OFFLINE) {
                    putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true)
                }
            }

            recognizer.setRecognitionListener(object : RecognitionListener {
                override fun onReadyForSpeech(params: Bundle?) {}
                override fun onBeginningOfSpeech() {}
                override fun onRmsChanged(rmsdB: Float) {}
                override fun onBufferReceived(buffer: ByteArray?) {}
                override fun onEndOfSpeech() {}

                override fun onError(error: Int) {
                    runCatching { recognizer.destroy() }
                    if (!cont.isActive) return
                    val (reason, msg) = when (error) {
                        SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS ->
                            SttErrorReason.PERMISSION_DENIED to (if (isAr) "مطلوب صلاحية الميكروفون." else "Microphone permission denied.")
                        SpeechRecognizer.ERROR_AUDIO, SpeechRecognizer.ERROR_RECOGNIZER_BUSY ->
                            SttErrorReason.MIC_BUSY to (if (isAr) "الميكروفون مشغول حاليًا." else "Microphone is busy.")
                        SpeechRecognizer.ERROR_NETWORK, SpeechRecognizer.ERROR_NETWORK_TIMEOUT,
                        SpeechRecognizer.ERROR_LANGUAGE_NOT_SUPPORTED, SpeechRecognizer.ERROR_LANGUAGE_UNAVAILABLE ->
                            SttErrorReason.OFFLINE_OR_NO_MODEL to (if (isAr) "حزمة اللغة أوفلاين غير محمّلة أو لا يوجد إنترنت." else "Offline speech pack missing or network unavailable.")
                        SpeechRecognizer.ERROR_CLIENT ->
                            SttErrorReason.RECOGNIZER_UNAVAILABLE to (if (isAr) "تعذر الاتصال بمحرك الصوت، سيتم استخدام نافذة الصوت." else "Speech service client error.")
                        else ->
                            SttErrorReason.NO_MATCH to (if (isAr) "لم أسمع أمرًا واضحًا." else "Could not recognize speech.")
                    }
                    cont.resume(SttOutcome.Error(reason, msg))
                }

                override fun onResults(results: Bundle?) {
                    val matches = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                    val scores = results?.getFloatArray(SpeechRecognizer.CONFIDENCE_SCORES)
                    runCatching { recognizer.destroy() }
                    if (!cont.isActive) return
                    val text = matches?.firstOrNull()?.trim().orEmpty()
                    val conf = scores?.firstOrNull()?.toDouble()?.takeIf { it in 0.0..1.0 } ?: 0.90
                    val shortLang = if (isAr) "ar" else "en"
                    if (text.isEmpty()) {
                        cont.resume(SttOutcome.Error(SttErrorReason.NO_MATCH, if (isAr) "لم أسمع أمرًا واضحًا." else "Empty speech result."))
                    } else {
                        cont.resume(SttOutcome.Recognized(text, shortLang, conf, usedOfflineEngine = useOnDevice))
                    }
                }

                override fun onPartialResults(partialResults: Bundle?) {}
                override fun onEvent(eventType: Int, params: Bundle?) {}
            })

            cont.invokeOnCancellation {
                runCatching { recognizer.cancel() }
                runCatching { recognizer.destroy() }
            }

            runCatching {
                recognizer.startListening(intent)
            }.onFailure { err ->
                runCatching { recognizer.destroy() }
                if (cont.isActive) {
                    cont.resume(
                        SttOutcome.Error(
                            SttErrorReason.RECOGNIZER_UNAVAILABLE,
                            err.message ?: (if (isAr) "تعذر بدء الاستماع." else "Failed to start listening.")
                        )
                    )
                }
            }
        }
    }
}
