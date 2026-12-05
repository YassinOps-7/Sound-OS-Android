package com.soundos.dave.ui.overlay

import android.annotation.SuppressLint
import android.app.Service
import android.content.Context
import android.content.Intent
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.RectF
import android.os.IBinder
import android.provider.Settings
import android.view.Choreographer
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import com.soundos.dave.MainActivity
import com.soundos.dave.audio.DaveEventBus
import com.soundos.dave.audio.ServiceCommandEvent
import com.soundos.dave.ui.dave.DaveColors
import com.soundos.dave.ui.dave.DaveMood
import com.soundos.dave.ui.dave.DaveStateMachine
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

/**
 * Floating Dave desktop-style overlay bubble (SYSTEM_ALERT_WINDOW).
 * Draggable over any app; tap Dave to trigger voice listening, double-tap to open main UI.
 */
class DaveOverlayService : Service() {

    private lateinit var windowManager: WindowManager
    private var overlayView: DaveOverlayView? = null
    private var layoutParams: WindowManager.LayoutParams? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            removeOverlay()
            stopSelf()
            return START_NOT_STICKY
        }
        if (!Settings.canDrawOverlays(this)) {
            stopSelf()
            return START_NOT_STICKY
        }
        if (overlayView == null) {
            showOverlay()
        }
        return START_STICKY
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun showOverlay() {
        windowManager = getSystemService(Context.WINDOW_SERVICE) as WindowManager
        val density = resources.displayMetrics.density
        val widthPx = (132 * density).toInt()
        val heightPx = (112 * density).toInt()

        val params = WindowManager.LayoutParams(
            widthPx,
            heightPx,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.END
            x = (16 * density).toInt()
            y = (120 * density).toInt()
        }
        layoutParams = params

        val view = DaveOverlayView(this).apply {
            var initialX = 0
            var initialY = 0
            var touchX = 0f
            var touchY = 0f
            var moved = false
            var lastTapMs = 0L

            setOnTouchListener { _, event ->
                when (event.action) {
                    MotionEvent.ACTION_DOWN -> {
                        initialX = params.x
                        initialY = params.y
                        touchX = event.rawX
                        touchY = event.rawY
                        moved = false
                        true
                    }
                    MotionEvent.ACTION_MOVE -> {
                        val dx = (touchX - event.rawX).toInt()
                        val dy = (event.rawY - touchY).toInt()
                        if (abs(dx) > 8 || abs(dy) > 8) moved = true
                        params.x = initialX + dx
                        params.y = initialY + dy
                        runCatching { windowManager.updateViewLayout(this, params) }
                        true
                    }
                    MotionEvent.ACTION_UP -> {
                        if (!moved) {
                            val now = System.currentTimeMillis()
                            if (now - lastTapMs < 350L) {
                                val open = Intent(this@DaveOverlayService, MainActivity::class.java)
                                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                                startActivity(open)
                            } else {
                                triggerWakeVisual()
                                DaveEventBus.emit(ServiceCommandEvent.OverlayTapped)
                            }
                            lastTapMs = now
                        }
                        true
                    }
                    else -> false
                }
            }
        }
        overlayView = view
        runCatching { windowManager.addView(view, params) }
    }

    private fun removeOverlay() {
        overlayView?.let { v ->
            v.stopAnimation()
            runCatching { windowManager.removeView(v) }
        }
        overlayView = null
    }

    override fun onDestroy() {
        removeOverlay()
        super.onDestroy()
    }

    companion object {
        const val ACTION_STOP = "com.soundos.dave.action.STOP_OVERLAY"

        val sharedStateMachine = DaveStateMachine(System.nanoTime() / 1_000_000_000.0)

        fun start(context: Context) {
            if (!Settings.canDrawOverlays(context)) return
            val intent = Intent(context, DaveOverlayService::class.java)
            context.startService(intent)
        }

        fun stop(context: Context) {
            val intent = Intent(context, DaveOverlayService::class.java).apply {
                action = ACTION_STOP
            }
            context.startService(intent)
        }
    }

    private class DaveOverlayView(context: Context) : View(context), Choreographer.FrameCallback {
        private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        private var running = true

        init {
            Choreographer.getInstance().postFrameCallback(this)
        }

        fun triggerWakeVisual() {
            sharedStateMachine.onWake(System.nanoTime() / 1_000_000_000.0)
        }

        fun stopAnimation() {
            running = false
            Choreographer.getInstance().removeFrameCallback(this)
        }

        override fun doFrame(frameTimeNanos: Long) {
            if (!running) return
            invalidate()
            Choreographer.getInstance().postFrameCallback(this)
        }

        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            val nowSec = System.nanoTime() / 1_000_000_000.0
            val snap = sharedStateMachine.step(nowSec)
            val s = minOf(width / 420f, height / 300f)
            val ox = (width - 420f * s) / 2f
            val oy = (height - 300f * s) / 2f

            fun px(x: Float) = ox + x * s
            fun py(y: Float) = oy + y * s

            val hx = 210f + snap.shakeOffsetX + snap.headOffsetX
            val hy = 150f + snap.headOffsetY

            // Shadow
            paint.style = Paint.Style.FILL
            paint.color = Color.argb(130, 0, 0, 0)
            canvas.drawOval(RectF(px(154f), py(238f), px(266f), py(256f)), paint)

            // Arms
            paint.color = DaveColors.BODY2.toInt()
            paint.strokeWidth = 14f * s
            paint.strokeCap = Paint.Cap.ROUND
            canvas.drawLine(px(178f), py(204f), px(snap.leftHandX), py(snap.leftHandY), paint)
            canvas.drawLine(px(242f), py(204f), px(snap.rightHandX), py(snap.rightHandY), paint)

            // Body + Chest Core
            paint.color = DaveColors.BODY.toInt()
            canvas.drawOval(RectF(px(170f), py(175f), px(250f), py(239f)), paint)
            paint.color = DaveColors.FACE.toInt()
            canvas.drawOval(RectF(px(195f), py(201f), px(225f), py(223f)), paint)
            paint.color = snap.accentHex.toInt()
            canvas.drawCircle(px(210f), py(212f), 6.5f * s, paint)

            // Ears
            paint.color = DaveColors.BODY2.toInt()
            canvas.drawOval(RectF(px(hx - 75f), py(hy - 13f), px(hx - 57f), py(hy + 21f)), paint)
            canvas.drawOval(RectF(px(hx + 57f), py(hy - 13f), px(hx + 75f), py(hy + 21f)), paint)

            // Antenna
            paint.color = DaveColors.BODY2.toInt()
            paint.strokeWidth = 5f * s
            canvas.drawLine(px(hx), py(hy - 42f), px(hx), py(hy - 72f), paint)
            paint.color = Color.argb(75, 94, 163, 255)
            canvas.drawCircle(px(hx), py(hy - 76f), 16f * s, paint)
            paint.color = snap.accentHex.toInt()
            canvas.drawCircle(px(hx), py(hy - 76f), 9f * s, paint)

            // Head + Visor
            paint.color = DaveColors.BODY.toInt()
            canvas.drawRoundRect(RectF(px(hx - 62f), py(hy - 48f), px(hx + 62f), py(hy + 44f)), 40f * s, 40f * s, paint)
            paint.color = DaveColors.FACE.toInt()
            canvas.drawRoundRect(RectF(px(hx - 48f), py(hy - 30f), px(hx + 48f), py(hy + 28f)), 24f * s, 24f * s, paint)

            // Pink cheeks
            paint.color = Color.argb(190, 166, 77, 89)
            canvas.drawOval(RectF(px(hx - 43f), py(hy + 7f), px(hx - 27f), py(hy + 17f)), paint)
            canvas.drawOval(RectF(px(hx + 27f), py(hy + 7f), px(hx + 43f), py(hy + 17f)), paint)

            // Eyes + white sparkle
            paint.color = DaveColors.EYE.toInt()
            val eyeR = if (snap.mood == DaveMood.OK) 7.5f else 10.5f
            canvas.drawCircle(px(hx - 20f), py(hy - 3f), eyeR * s, paint)
            canvas.drawCircle(px(hx + 20f), py(hy - 3f), eyeR * s, paint)
            paint.color = Color.WHITE
            canvas.drawCircle(px(hx - 17.5f), py(hy - 6.5f), 3f * s, paint)
            canvas.drawCircle(px(hx + 22.5f), py(hy - 6.5f), 3f * s, paint)

            // Mouth
            if (snap.mouthLevel > 0.06f) {
                paint.color = DaveColors.TALK_MOUTH_INNER.toInt()
                canvas.drawOval(RectF(px(hx - 10f), py(hy + 9f), px(hx + 10f), py(hy + 21f)), paint)
            } else {
                paint.style = Paint.Style.STROKE
                paint.strokeWidth = 3.5f * s
                val arc = RectF(px(hx - 10f), py(hy + 6f), px(hx + 10f), py(hy + 18f))
                canvas.drawArc(arc, 15f, 150f, false, paint)
            }
            paint.style = Paint.Style.FILL

            // Status dot
            if (snap.mood == DaveMood.OK) {
                paint.color = DaveColors.GOLD.toInt()
                for (i in 0 until 5) {
                    val a = i * 2.0 * PI / 5.0 + nowSec
                    canvas.drawCircle(
                        px(210f + (95.0 * cos(a)).toFloat()),
                        py(150f + (70.0 * sin(a)).toFloat()),
                        5f * s,
                        paint
                    )
                }
            }
        }
    }
}
