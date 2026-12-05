package com.soundos.dave.ui.dave

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin

enum class DaveMood {
    IDLE,
    LISTENING,
    HEARD,
    OK,
    FAIL
}

/**
 * Exact RGB colors from `Sound-OS/ui_tts/dave_character.py`.
 */
object DaveColors {
    const val ACCENT = 0xFF5EA3FFL
    const val GREEN = 0xFF34C759L
    const val RED = 0xFFFF3B30L
    const val WHITE = 0xFFFFFFFFL
    const val GOLD = 0xFFFFD60AL
    const val BODY = 0xFFF2F5FBL
    const val BODY2 = 0xFFA8B5CEL
    const val FACE = 0xFF14171FL
    const val EYE = 0xFF6FE3FFL
    const val BLUSH = 0xFFA64D59L
    const val TALK_MOUTH_OUTER = 0xFF10283FL
    const val TALK_MOUTH_INNER = 0xFF329BCBL
    const val CLOUD = 0xFFF0F4FCL
    const val STAGE_BG = 0xFF13161CL
}

/**
 * 1:1 Pure Kotlin state machine ported from `Sound-OS/ui_tts/dave_character.py`.
 * Zero Android imports.
 */
class DaveStateMachine(initialNowSec: Double = 0.0) {

    companion object {
        const val RESULT_SECONDS = 2.0
    }

    var state: DaveMood = DaveMood.IDLE
        private set
    var heardText: String = ""
        private set
    var mouthLevel: Float = 0f
        private set
    var bubbleAlpha: Float = 0f
        private set

    private var t0: Double = initialNowSec
    private var stateT: Double = initialNowSec
    private var lastT: Double? = null
    private var talkTarget: Float = 0f
    private var talkT: Double = -10.0

    // Smoothed pose matching dave_character.py: [hx, hy, rot, lhx, lhy, rhx, rhy]
    private val pose = doubleArrayOf(0.0, 0.0, 0.0, 158.0, 226.0, 262.0, 226.0)

    fun easeOut(p: Double): Double {
        val c = max(0.0, min(1.0, p))
        return 1.0 - (1.0 - c).pow(3.0)
    }

    fun easeBack(p: Double): Double {
        val c = max(0.0, min(1.0, p)) - 1.0
        return 1.0 + 2.70158 * c.pow(3.0) + 1.70158 * c.pow(2.0)
    }

    fun onWake(nowSec: Double) {
        state = DaveMood.LISTENING
        stateT = nowSec
        heardText = ""
    }

    fun onHeard(text: String, nowSec: Double) {
        state = DaveMood.HEARD
        stateT = nowSec
        heardText = text
    }

    fun onDone(success: Boolean, nowSec: Double) {
        state = if (success) DaveMood.OK else DaveMood.FAIL
        stateT = nowSec
    }

    fun setMouth(level: Float, nowSec: Double) {
        talkTarget = level.coerceIn(0f, 1f)
        talkT = nowSec
    }

    data class FrameSnapshot(
        val mood: DaveMood,
        val elapsedSec: Double,
        val stateElapsedSec: Double,
        val accentHex: Long,
        val shakeOffsetX: Float,
        val headOffsetX: Float,
        val headOffsetY: Float,
        val hopOffsetY: Float,
        val headRotRad: Float,
        val leftHandX: Float,
        val leftHandY: Float,
        val rightHandX: Float,
        val rightHandY: Float,
        val bubbleAlpha: Float,
        val mouthLevel: Float,
        val isThinking: Boolean
    )

    fun step(nowSec: Double, speaking: Boolean = false): FrameSnapshot {
        val dt = if (lastT != null) min(0.1, max(0.001, nowSec - lastT!!)) else 1.0 / 60.0
        lastT = nowSec

        val t = nowSec - t0
        var st = nowSec - stateT
        if ((state == DaveMood.OK || state == DaveMood.FAIL) && st > RESULT_SECONDS) {
            state = DaveMood.IDLE
            stateT = nowSec
            heardText = ""
            st = 0.0
        }

        val thinking = state == DaveMood.LISTENING || state == DaveMood.HEARD
        val accent = when (state) {
            DaveMood.OK -> DaveColors.GREEN
            DaveMood.FAIL -> DaveColors.RED
            else -> DaveColors.ACCENT
        }

        var dx = 0f
        if (state == DaveMood.FAIL && st > 0.3) {
            val k = st - 0.3
            if (k < 0.6) {
                dx = (9.0 * sin(k * 45.0) * (1.0 - k / 0.6)).toFloat()
            }
        }

        val bubTarget = if (thinking && !speaking) 1f else 0f
        bubbleAlpha += ((bubTarget - bubbleAlpha) * (1.0 - exp(-dt * 7.5))).toFloat()

        val activeTalkTarget = if (nowSec - talkT > 0.4) 0f else talkTarget
        mouthLevel += ((activeTalkTarget - mouthLevel) * (1.0 - exp(-dt * 30.0))).toFloat()

        val sw = sin(t * 1.6)
        val tg = when {
            thinking -> doubleArrayOf(
                3.0 * sin(t * 1.1), 2.0 * sin(t * 3.0), 0.14 + 0.06 * sin(t * 1.5),
                166.0, 230.0 + 2.0 * sw, 278.0, 186.0
            )
            state == DaveMood.OK -> {
                val hop = abs(sin(st * 7.0)) * exp(-st * 1.6)
                val w = sin(st * 14.0) * 5.0
                doubleArrayOf(
                    0.0, -22.0 * hop, 0.07 * sin(st * 9.0) * exp(-st * 1.2),
                    124.0, 166.0 + w, 296.0, 166.0 - w
                )
            }
            state == DaveMood.FAIL -> {
                val e = easeOut(st / 0.5)
                doubleArrayOf(
                    0.0, 8.0 * e + 1.5 * sin(t * 2.0), -0.14 * e,
                    166.0, 238.0, 254.0, 238.0
                )
            }
            else -> doubleArrayOf(
                5.0 * sin(t * 0.9), 3.0 * sin(t * 1.7), 0.10 * sin(t * 1.3),
                158.0 + 2.0 * sw, 226.0, 262.0 - 2.0 * sw, 226.0
            )
        }
        tg[1] -= 2.0 * mouthLevel
        val f = 1.0 - exp(-dt * 10.7)
        for (i in 0 until 7) {
            pose[i] += (tg[i] - pose[i]) * f
        }

        return FrameSnapshot(
            mood = state,
            elapsedSec = t,
            stateElapsedSec = st,
            accentHex = accent,
            shakeOffsetX = dx,
            headOffsetX = pose[0].toFloat(),
            headOffsetY = pose[1].toFloat(),
            hopOffsetY = pose[1].toFloat(),
            headRotRad = pose[2].toFloat(),
            leftHandX = pose[3].toFloat(),
            leftHandY = pose[4].toFloat(),
            rightHandX = pose[5].toFloat(),
            rightHandY = pose[6].toFloat(),
            bubbleAlpha = bubbleAlpha,
            mouthLevel = mouthLevel,
            isThinking = thinking
        )
    }
}
