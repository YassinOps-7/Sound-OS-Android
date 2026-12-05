package com.soundos.dave.audio

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.soundos.dave.MainActivity
import com.soundos.dave.R
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * ForegroundService with microphone type for battery-conscious RMS VAD wake listening.
 */
class DaveListeningService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var vadJob: Job? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopVadLoop()
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
            return START_NOT_STICKY
        }
        createNotificationChannel()
        val notification = buildNotification()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            startForeground(
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
            )
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
        startVadLoop()
        return START_STICKY
    }

    private fun startVadLoop() {
        if (vadJob?.isActive == true) return
        val hasMic = ContextCompat.checkSelfPermission(
            this,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
        if (!hasMic) return

        vadJob = serviceScope.launch {
            val buf = ShortArray(AudioMath.SAMPLES_PER_FRAME)
            var lastTriggerMs = 0L
            while (isActive) {
                if (isListeningPaused) {
                    delay(180)
                    continue
                }
                val session = runCatching { AndroidAudioCaptureSession() }.getOrNull()
                if (session == null || !session.isInitialized) {
                    session?.close()
                    delay(800)
                    continue
                }
                session.use { cap ->
                    var consecutiveSpeech = 0
                    while (isActive && !isListeningPaused) {
                        val read = cap.readFrame(buf)
                        if (read <= 0) break
                        val rms = AudioMath.computeRms(buf, read)
                        if (AudioMath.isSpeechFrame(rms, threshold = 650.0)) {
                            consecutiveSpeech++
                            val now = System.currentTimeMillis()
                            if (consecutiveSpeech >= 4 && (now - lastTriggerMs) > 4000L) {
                                lastTriggerMs = now
                                DaveEventBus.emit(ServiceCommandEvent.SpeechEnergyDetected)
                                break
                            }
                        } else {
                            consecutiveSpeech = 0
                        }
                    }
                }
                delay(350)
            }
        }
    }

    private fun stopVadLoop() {
        vadJob?.cancel()
        vadJob = null
    }

    override fun onDestroy() {
        stopVadLoop()
        serviceScope.cancel()
        super.onDestroy()
    }

    private fun createNotificationChannel() {
        val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val channel = NotificationChannel(
            CHANNEL_ID,
            getString(R.string.listening_notification_title),
            NotificationManager.IMPORTANCE_LOW
        )
        manager.createNotificationChannel(channel)
    }

    private fun buildNotification(): Notification {
        val openIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE
        )
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle(getString(R.string.listening_notification_title))
            .setContentText(getString(R.string.listening_notification_body))
            .setSmallIcon(android.R.drawable.ic_btn_speak_now)
            .setContentIntent(openIntent)
            .setOngoing(true)
            .build()
    }

    companion object {
        const val CHANNEL_ID = "soundos_listening_channel"
        const val NOTIFICATION_ID = 1001
        const val ACTION_STOP = "com.soundos.dave.action.STOP_LISTENING"

        @Volatile
        var isListeningPaused: Boolean = false

        fun start(context: Context) {
            val intent = Intent(context, DaveListeningService::class.java)
            context.startForegroundService(intent)
        }

        fun stop(context: Context) {
            val intent = Intent(context, DaveListeningService::class.java).apply {
                action = ACTION_STOP
            }
            context.startService(intent)
        }
    }
}
