package com.soundos.dave.audio

import android.annotation.SuppressLint
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import kotlin.math.sqrt

/**
 * 16 kHz mono 16-bit PCM audio capture + RMS VAD matching Sound-OS audio/recorder.py.
 */
object AudioMath {
    const val SAMPLE_RATE_HZ = 16_000
    const val FRAME_MS = 30
    const val SAMPLES_PER_FRAME = SAMPLE_RATE_HZ * FRAME_MS / 1000 // 480

    fun computeRms(samples: ShortArray, count: Int = samples.size): Double {
        if (count <= 0) return 0.0
        var sumSq = 0.0
        for (i in 0 until count) {
            val v = samples[i].toDouble()
            sumSq += v * v
        }
        return sqrt(sumSq / count)
    }

    fun isSpeechFrame(rms: Double, threshold: Double = 350.0): Boolean = rms >= threshold
}

interface AudioCaptureSession : AutoCloseable {
    fun readFrame(buffer: ShortArray): Int
}

class AndroidAudioCaptureSession : AudioCaptureSession {
    private val minBufBytes = AudioRecord.getMinBufferSize(
        AudioMath.SAMPLE_RATE_HZ,
        AudioFormat.CHANNEL_IN_MONO,
        AudioFormat.ENCODING_PCM_16BIT
    ).coerceAtLeast(AudioMath.SAMPLES_PER_FRAME * 4)

    @SuppressLint("MissingPermission")
    private val recorder = AudioRecord(
        MediaRecorder.AudioSource.VOICE_RECOGNITION,
        AudioMath.SAMPLE_RATE_HZ,
        AudioFormat.CHANNEL_IN_MONO,
        AudioFormat.ENCODING_PCM_16BIT,
        minBufBytes
    )

    init {
        if (recorder.state == AudioRecord.STATE_INITIALIZED) {
            recorder.startRecording()
        }
    }

    val isInitialized: Boolean
        get() = recorder.state == AudioRecord.STATE_INITIALIZED

    override fun readFrame(buffer: ShortArray): Int {
        if (recorder.state != AudioRecord.STATE_INITIALIZED) return -1
        return recorder.read(buffer, 0, buffer.size)
    }

    override fun close() {
        runCatching {
            if (recorder.recordingState == AudioRecord.RECORDSTATE_RECORDING) {
                recorder.stop()
            }
        }
        runCatching { recorder.release() }
    }
}

class AudioPipeline(
    private val sessionFactory: () -> AudioCaptureSession = { AndroidAudioCaptureSession() },
    private val rmsThreshold: Double = 350.0,
    private val silenceFramesToStop: Int = 25
) {
    /**
     * Captures a single utterance up to [maxSeconds] using RMS VAD.
     * Lifecycle-safe: always releases [AudioCaptureSession] in `use`.
     */
    suspend fun recordUtterance(
        maxSeconds: Double = 6.0,
        onRmsLevel: (Double) -> Unit = {}
    ): ShortArray = withContext(Dispatchers.IO) {
        val maxFrames = ((maxSeconds * 1000.0) / AudioMath.FRAME_MS).toInt().coerceAtLeast(1)
        val buffer = ShortArray(AudioMath.SAMPLES_PER_FRAME)
        val collected = ArrayList<Short>(maxFrames * AudioMath.SAMPLES_PER_FRAME)
        var heardSpeech = false
        var silentFrames = 0

        sessionFactory().use { session ->
            for (frame in 0 until maxFrames) {
                if (!isActive) break
                val read = session.readFrame(buffer)
                if (read <= 0) break
                val rms = AudioMath.computeRms(buffer, read)
                onRmsLevel(rms)
                for (i in 0 until read) collected.add(buffer[i])
                if (AudioMath.isSpeechFrame(rms, rmsThreshold)) {
                    heardSpeech = true
                    silentFrames = 0
                } else if (heardSpeech) {
                    silentFrames++
                    if (silentFrames >= silenceFramesToStop) break
                }
            }
        }
        collected.toShortArray()
    }
}
