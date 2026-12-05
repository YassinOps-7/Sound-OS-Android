package com.soundos.dave.ui.dave

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.soundos.dave.ui.theme.SoundOSDaveTheme
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/**
 * 1:1 Compose Canvas port of `Sound-OS/ui_tts/dave_character.py`.
 */
@Composable
fun DaveCharacterCanvas(
    stateMachine: DaveStateMachine,
    isSpeaking: Boolean,
    mouthLevel: Float,
    modifier: Modifier = Modifier,
    onTapDave: (() -> Unit)? = null
) {
    var frameTickNanos by remember { mutableLongStateOf(0L) }

    LaunchedEffect(Unit) {
        while (true) {
            withFrameNanos { nanos ->
                frameTickNanos = nanos
            }
        }
    }

    val nowSec = if (frameTickNanos == 0L) {
        System.nanoTime() / 1_000_000_000.0
    } else {
        frameTickNanos / 1_000_000_000.0
    }
    LaunchedEffect(mouthLevel, isSpeaking) {
        if (isSpeaking) {
            stateMachine.setMouth(mouthLevel, nowSec)
        }
    }

    val snap = stateMachine.step(nowSec, speaking = isSpeaking)

    val clickMod = if (onTapDave != null) {
        Modifier.clickable(
            interactionSource = remember { MutableInteractionSource() },
            indication = null,
            onClick = onTapDave
        )
    } else {
        Modifier
    }

    Canvas(modifier = modifier.size(320.dp, 230.dp).then(clickMod)) {
        val sx = size.width / 420f
        val sy = size.height / 300f
        val s = minOf(sx, sy)
        val ox = (size.width - 420f * s) / 2f
        val oy = (size.height - 300f * s) / 2f

        fun px(x: Float) = ox + x * s
        fun py(y: Float) = oy + y * s

        val t = snap.elapsedSec
        val st = snap.stateElapsedSec
        val ok = snap.mood == DaveMood.OK
        val fail = snap.mood == DaveMood.FAIL
        val thinking = snap.isThinking
        val dx = snap.shakeOffsetX
        val hxOff = snap.headOffsetX
        val hyOff = snap.headOffsetY

        val accentColor = Color(snap.accentHex)
        val bodyColor = Color(DaveColors.BODY)
        val body2Color = Color(DaveColors.BODY2)
        val faceColor = Color(DaveColors.FACE)
        val eyeColor = Color(DaveColors.EYE)
        val blushColor = Color(DaveColors.BLUSH)
        val goldColor = Color(DaveColors.GOLD)
        val greenColor = Color(DaveColors.GREEN)

        // 1. Ground shadow (shrinks when Dave hops)
        val lift = min(1.0, max(0.0, -hyOff.toDouble()) / 22.0).toFloat()
        val shadRx = 54f * (1f - 0.25f * lift)
        val shadRy = 8f * (1f - 0.25f * lift)
        drawOval(
            color = Color.Black.copy(alpha = 0.43f),
            topLeft = Offset(px(210f + dx - shadRx), py(246f - shadRy)),
            size = Size(shadRx * 2f * s, shadRy * 2f * s)
        )

        // 2. Arms + Body
        val bodyOx = dx + hxOff * 0.3f
        val bodyOy = hyOff * 0.5f

        drawLine(
            color = body2Color,
            start = Offset(px(178f + bodyOx), py(204f + bodyOy)),
            end = Offset(px(snap.leftHandX + bodyOx), py(snap.leftHandY + bodyOy)),
            strokeWidth = 15f * s,
            cap = StrokeCap.Round
        )
        drawLine(
            color = body2Color,
            start = Offset(px(242f + bodyOx), py(204f + bodyOy)),
            end = Offset(px(snap.rightHandX + bodyOx), py(snap.rightHandY + bodyOy)),
            strokeWidth = 15f * s,
            cap = StrokeCap.Round
        )

        drawOval(
            color = body2Color,
            topLeft = Offset(px(210f - 40f + bodyOx), py(210f - 33f + bodyOy)),
            size = Size(80f * s, 66f * s)
        )
        drawOval(
            color = bodyColor,
            topLeft = Offset(px(210f - 40f + bodyOx), py(207f - 32f + bodyOy)),
            size = Size(80f * s, 64f * s)
        )
        drawOval(
            color = faceColor,
            topLeft = Offset(px(210f - 15f + bodyOx), py(212f - 11f + bodyOy)),
            size = Size(30f * s, 22f * s)
        )
        val glow = (0.55 + 0.45 * sin(t * 3.0)).toFloat()
        drawCircle(
            color = accentColor.copy(alpha = (130f + 125f * glow) / 255f),
            radius = 6.5f * s,
            center = Offset(px(210f + bodyOx), py(212f + bodyOy))
        )

        // 3. Head (rotates slightly around neck pivot)
        val headCenterX = 210f + dx + hxOff
        val headCenterY = 150f + hyOff
        val rotDeg = (snap.headRotRad * 180.0 / PI).toFloat()

        rotate(degrees = rotDeg, pivot = Offset(px(headCenterX), py(headCenterY + 50f))) {
            // Ears
            drawOval(
                color = body2Color,
                topLeft = Offset(px(headCenterX - 66f - 9f), py(headCenterY + 4f - 17f)),
                size = Size(18f * s, 34f * s)
            )
            drawOval(
                color = body2Color,
                topLeft = Offset(px(headCenterX + 66f - 9f), py(headCenterY + 4f - 17f)),
                size = Size(18f * s, 34f * s)
            )

            // Antenna
            var ax = (6.0 * sin(t * 2.2)).toFloat()
            var ay = -74f
            if (thinking) ax = (8.0 * sin(t * 5.0)).toFloat()
            else if (ok) ax = 0f
            else if (fail) { ax = -13f; ay = -62f }

            val antennaPath = Path().apply {
                moveTo(px(headCenterX), py(headCenterY - 42f))
                lineTo(px(headCenterX + ax * 0.5f), py(headCenterY - 58f))
                lineTo(px(headCenterX + ax), py(headCenterY + ay + 4f))
            }
            drawPath(
                path = antennaPath,
                color = body2Color,
                style = Stroke(width = 4f * s, cap = StrokeCap.Round)
            )
            val pulse = min(1.0, 0.6 + 0.4 * sin(t * (if (thinking) 7.0 else 3.0)) + 0.5 * snap.mouthLevel).toFloat()
            drawCircle(
                color = accentColor.copy(alpha = (70f * pulse) / 255f),
                radius = 15f * s,
                center = Offset(px(headCenterX + ax), py(headCenterY + ay))
            )
            drawCircle(
                color = accentColor,
                radius = 8f * s,
                center = Offset(px(headCenterX + ax), py(headCenterY + ay))
            )

            // Head outer shell + specular highlight
            drawRoundRect(
                color = body2Color,
                topLeft = Offset(px(headCenterX - 62f), py(headCenterY - 46f)),
                size = Size(124f * s, 94f * s),
                cornerRadius = CornerRadius(42f * s, 42f * s)
            )
            drawRoundRect(
                color = bodyColor,
                topLeft = Offset(px(headCenterX - 62f), py(headCenterY - 48f)),
                size = Size(124f * s, 92f * s),
                cornerRadius = CornerRadius(42f * s, 42f * s)
            )
            drawOval(
                color = Color.White.copy(alpha = 0.47f),
                topLeft = Offset(px(headCenterX - 52f), py(headCenterY - 39f)),
                size = Size(32f * s, 12f * s)
            )

            // Face visor
            drawRoundRect(
                color = faceColor,
                topLeft = Offset(px(headCenterX - 48f), py(headCenterY - 30f)),
                size = Size(96f * s, 58f * s),
                cornerRadius = CornerRadius(24f * s, 24f * s)
            )

            // Cheeks / Blush (warm coral-pink matching Dave avatar)
            val blushAlpha = if (ok) 0.90f else 0.72f
            drawOval(
                color = blushColor.copy(alpha = blushAlpha),
                topLeft = Offset(px(headCenterX - 35f - 8.5f), py(headCenterY + 12f - 4.8f)),
                size = Size(17f * s, 9.6f * s)
            )
            drawOval(
                color = blushColor.copy(alpha = blushAlpha),
                topLeft = Offset(px(headCenterX + 35f - 8.5f), py(headCenterY + 12f - 4.8f)),
                size = Size(17f * s, 9.6f * s)
            )

            // Eyes
            val (lx, ly) = when {
                thinking -> (6.0 * sin(t * 1.7)).toFloat() to (-4.0 + 1.5 * sin(t * 2.3)).toFloat()
                fail -> 0f to 4f
                else -> (3.0 * sin(t * 0.8)).toFloat() to (1.5 * sin(t * 0.55)).toFloat()
            }
            val u = t % 3.8
            val blink = if (u < 0.14 && !thinking) (1.0 - 0.92 * sin(PI * u / 0.14)).toFloat() else 1f

            for (sg in listOf(-1, 1)) {
                val cx = headCenterX + sg * 20f + lx
                val cy = headCenterY - 3f + ly
                if (ok) {
                    val arcPath = Path()
                    val steps = 20
                    for (i in 0..steps) {
                        val a = PI * 1.05 + (PI * 0.90) * i / steps
                        val x = px(cx + (9.0 * cos(a)).toFloat())
                        val y = py(cy + 4f + (9.0 * sin(a)).toFloat())
                        if (i == 0) arcPath.moveTo(x, y) else arcPath.lineTo(x, y)
                    }
                    drawPath(arcPath, color = eyeColor, style = Stroke(width = 4.5f * s, cap = StrokeCap.Round))
                } else {
                    val rx = if (fail) 7.5f else 9.8f
                    val ry = (if (fail) 8.5f else 12.2f) * blink
                    drawOval(
                        color = eyeColor.copy(alpha = 0.24f),
                        topLeft = Offset(px(cx - rx - 5.5f), py(cy - ry - 5.5f)),
                        size = Size((rx + 5.5f) * 2f * s, (ry + 5.5f) * 2f * s)
                    )
                    drawOval(
                        color = eyeColor,
                        topLeft = Offset(px(cx - rx), py(cy - ry)),
                        size = Size(rx * 2f * s, ry * 2f * s)
                    )
                    if (blink > 0.5f) {
                        drawCircle(
                            color = Color.White,
                            radius = 3.2f * s,
                            center = Offset(px(cx + 2.5f), py(cy - 4f))
                        )
                    }
                }
            }

            if (fail) {
                drawLine(
                    color = eyeColor,
                    start = Offset(px(headCenterX - 31f), py(headCenterY - 14f)),
                    end = Offset(px(headCenterX - 12f), py(headCenterY - 22f)),
                    strokeWidth = 3.2f * s,
                    cap = StrokeCap.Round
                )
                drawLine(
                    color = eyeColor,
                    start = Offset(px(headCenterX + 12f), py(headCenterY - 22f)),
                    end = Offset(px(headCenterX + 31f), py(headCenterY - 14f)),
                    strokeWidth = 3.2f * s,
                    cap = StrokeCap.Round
                )
                if (st > 0.5) {
                    val pr = (((st - 0.5) * 0.8) % 1.0).toFloat()
                    drawOval(
                        color = Color(0xFF82C8FF).copy(alpha = (220f * (1f - pr)) / 255f),
                        topLeft = Offset(px(headCenterX - 27f), py(headCenterY + 9f + pr * 16f - 4.6f)),
                        size = Size(6f * s, 9.2f * s)
                    )
                }
            }

            // Mouth
            val talk = snap.mouthLevel
            when {
                talk > 0.04f -> {
                    val ry = 2f + 9.5f * talk
                    val rx = 6f + 5f * talk
                    val cy = headCenterY + 13.5f + 3.5f * talk
                    drawOval(
                        color = Color(DaveColors.TALK_MOUTH_OUTER),
                        topLeft = Offset(px(headCenterX - rx), py(cy - ry)),
                        size = Size(rx * 2f * s, ry * 2f * s)
                    )
                    if (talk > 0.25f) {
                        drawOval(
                            color = Color(DaveColors.TALK_MOUTH_INNER),
                            topLeft = Offset(px(headCenterX - rx * 0.6f), py(cy + ry * 0.45f - ry * 0.45f)),
                            size = Size(rx * 1.2f * s, ry * 0.9f * s)
                        )
                    }
                }
                ok -> {
                    val smile = Path()
                    for (i in 0..24) {
                        val a = PI * i / 24.0
                        val x = px(headCenterX + (11.0 * cos(a)).toFloat())
                        val y = py(headCenterY + 8f + (12.0 * sin(a)).toFloat())
                        if (i == 0) smile.moveTo(x, y) else smile.lineTo(x, y)
                    }
                    smile.close()
                    drawPath(smile, color = Color(DaveColors.TALK_MOUTH_INNER))
                }
                fail -> {
                    val frown = Path()
                    for (i in 0..20) {
                        val a = PI * 1.15 + (PI * 0.70) * i / 20.0
                        val x = px(headCenterX + (9.0 * cos(a)).toFloat())
                        val y = py(headCenterY + 24f + (7.0 * sin(a)).toFloat())
                        if (i == 0) frown.moveTo(x, y) else frown.lineTo(x, y)
                    }
                    drawPath(frown, color = eyeColor, style = Stroke(width = 3.2f * s, cap = StrokeCap.Round))
                }
                thinking -> {
                    val ry = (4.2 + 0.8 * sin(t * 5.0)).toFloat()
                    drawOval(
                        color = eyeColor,
                        topLeft = Offset(px(headCenterX + lx * 0.5f - 3.6f), py(headCenterY + 15f - ry)),
                        size = Size(7.2f * s, ry * 2f * s)
                    )
                }
                else -> {
                    val smile = Path()
                    for (i in 0..20) {
                        val a = PI * 0.2 + (PI * 0.6) * i / 20.0
                        val x = px(headCenterX + (9.0 * cos(a)).toFloat())
                        val y = py(headCenterY + 9f + (6.5 * sin(a)).toFloat())
                        if (i == 0) smile.moveTo(x, y) else smile.lineTo(x, y)
                    }
                    drawPath(smile, color = eyeColor, style = Stroke(width = 3.2f * s, cap = StrokeCap.Round))
                }
            }
        }

        // 4. Thought bubble while listening / working
        if (snap.bubbleAlpha > 0.03f && !isSpeaking) {
            val sc = stateMachine.easeOut(snap.bubbleAlpha.toDouble()).toFloat()
            val cl = Color(DaveColors.CLOUD).copy(alpha = sc.coerceIn(0f, 1f))
            val bOx = dx + hxOff * 0.5f
            val bOy = hyOff * 0.5f
            drawCircle(color = cl, radius = 3.4f * s * sc, center = Offset(px(268f + bOx), py(118f + bOy)))
            drawCircle(color = cl, radius = 5.5f * s * sc, center = Offset(px(283f + bOx), py(100f + bOy)))
            drawOval(
                color = cl,
                topLeft = Offset(px(338f - 40f * sc + bOx), py(70f - 22f * sc + bOy)),
                size = Size(80f * sc * s, 44f * sc * s)
            )
            drawCircle(color = cl, radius = 16f * s * sc, center = Offset(px(316f + bOx), py(64f + bOy)))
            drawCircle(color = cl, radius = 20f * s * sc, center = Offset(px(342f + bOx), py(55f + bOy)))
            drawCircle(color = cl, radius = 15f * s * sc, center = Offset(px(362f + bOx), py(65f + bOy)))
            for (i in 0 until 3) {
                val yy = 70f - 5f * max(0.0, sin(t * 6.0 - i * 0.9)).toFloat()
                drawCircle(
                    color = Color(0xFF465578).copy(alpha = sc.coerceIn(0f, 1f)),
                    radius = 4.5f * s * sc,
                    center = Offset(px(318f + i * 20f + bOx), py(yy + bOy))
                )
            }
        }

        // 5. 7 Orbiting Sparkles when done (OK)
        if (ok && st < 1.7) {
            val life = (st / 1.7).toFloat()
            val alpha = (1f - life * life).coerceIn(0f, 1f)
            val rad = (80.0 + 55.0 * stateMachine.easeOut(life.toDouble())).toFloat()
            for (i in 0 until 7) {
                val a = i * 2.0 * PI / 7.0 + 0.4 + st * 0.5
                val sxPos = 210f + (cos(a) * rad * 1.25).toFloat()
                val syPos = 160f + (sin(a) * rad * 0.8).toFloat()
                val col = (if (i % 2 == 1) greenColor else goldColor).copy(alpha = alpha)
                drawStar(px(sxPos), py(syPos), (4f + 7f * (1f - life)) * s, col)
            }
        }
    }
}

private fun DrawScope.drawStar(cx: Float, cy: Float, r: Float, color: Color) {
    val path = Path()
    for (i in 0 until 8) {
        val a = -PI / 2.0 + i * PI / 4.0
        val rr = if (i % 2 == 0) r else r * 0.38f
        val x = cx + (rr * cos(a)).toFloat()
        val y = cy + (rr * sin(a)).toFloat()
        if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
    }
    path.close()
    drawPath(path = path, color = color)
}

@Preview(showBackground = true, backgroundColor = 0xFF0B1020)
@Composable
private fun DaveCharacterCanvasPreview() {
    SoundOSDaveTheme(darkTheme = true, dynamicColor = false) {
        DaveCharacterCanvas(
            stateMachine = DaveStateMachine(0.0),
            isSpeaking = false,
            mouthLevel = 0f
        )
    }
}
