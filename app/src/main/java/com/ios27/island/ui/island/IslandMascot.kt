package com.ios27.island.ui.island

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.sin

/** Small original companion, drawn in Compose so it needs no bundled artwork or animation assets. */
@Composable
fun IslandMascot(
    modifier: Modifier = Modifier,
    accent: Color,
    activity: MascotActivity,
    size: Dp = 38.dp,
    animate: Boolean = true
) {
    val motion: Float = if (animate) {
        val transition = rememberInfiniteTransition(label = "islandMascot")
        transition.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(tween(if (activity == MascotActivity.DELIVERY) 650 else 1100, easing = LinearEasing), RepeatMode.Reverse),
            label = "mascotMotion"
        ).value
    } else remember { mutableFloatStateOf(0f) }.floatValue
    Canvas(modifier = modifier.size(size)) {
        val unit = minOf(this.size.width, this.size.height) / 40f
        val cx = this.size.width * 0.52f
        val bob = when (activity) {
            MascotActivity.MUSIC -> sin(motion * Math.PI * 2).toFloat() * unit * 2.4f
            MascotActivity.CHARGING -> -motion * unit * 2f
            MascotActivity.NOTIFICATION, MascotActivity.INCOMING_CALL, MascotActivity.DRAG -> sin(motion * Math.PI).toFloat() * -unit * 1.6f
            MascotActivity.DELIVERY -> sin(motion * Math.PI * 2).toFloat() * unit * 0.8f
            MascotActivity.ONGOING_CALL -> 0f
            else -> sin(motion * Math.PI * 2).toFloat() * unit
        }
        val headY = this.size.height * 0.42f + bob
        val radius = unit * 10f
        val bodyTop = headY + radius * 0.72f
        val ink = Color(0xFF101820)
        val line = Stroke(width = unit * 2.4f, cap = StrokeCap.Round)

        // Soft shadow and rounded, warm-colored mascot silhouette.
        drawCircle(Color.Black.copy(alpha = 0.2f), radius * 1.05f, Offset(cx, headY + unit * 1.5f))
        drawCircle(accent, radius, Offset(cx, headY))
        drawRoundRect(accent.copy(alpha = 0.9f), Offset(cx - unit * 9f, bodyTop), androidx.compose.ui.geometry.Size(unit * 18f, unit * 13f), androidx.compose.ui.geometry.CornerRadius(unit * 6f))
        drawCircle(ink, unit * 1.05f, Offset(cx - unit * 3.4f, headY - unit * 1.4f))
        drawCircle(ink, unit * 1.05f, Offset(cx + unit * 3.4f, headY - unit * 1.4f))
        drawArc(ink, 0f, 180f, false, Offset(cx - unit * 2.6f, headY + unit * 0.5f), androidx.compose.ui.geometry.Size(unit * 5.2f, unit * 3f), style = Stroke(width = unit, cap = StrokeCap.Round))

        fun arm(startX: Float, endX: Float, raised: Float) {
            drawLine(accent, Offset(startX, bodyTop + unit * 3f), Offset(endX, bodyTop + unit * raised), unit * 3f, cap = StrokeCap.Round)
        }
        val wave = sin(motion * Math.PI * 2).toFloat()
        when (activity) {
            MascotActivity.MUSIC -> {
                arm(cx - unit * 8f, cx - unit * 14f, 1f + wave)
                arm(cx + unit * 8f, cx + unit * 14f, 1f - wave)
            }
            MascotActivity.INCOMING_CALL, MascotActivity.NOTIFICATION -> {
                arm(cx - unit * 8f, cx - unit * 14f, 1f)
                arm(cx + unit * 8f, cx + unit * 14f, 1f + wave)
            }
            MascotActivity.ONGOING_CALL -> {
                arm(cx + unit * 8f, cx + unit * 11f, -2f)
                drawRoundRect(ink, Offset(cx + unit * 7f, headY - unit * 8f), androidx.compose.ui.geometry.Size(unit * 3f, unit * 6f), androidx.compose.ui.geometry.CornerRadius(unit))
            }
            MascotActivity.DELIVERY -> {
                arm(cx - unit * 8f, cx - unit * 14f, 1f + wave)
                arm(cx + unit * 8f, cx + unit * 14f, 1f - wave)
                drawCircle(Color.White, unit * 2f, Offset(cx + unit * 14f, bodyTop + unit * 2f))
            }
            MascotActivity.DRAG -> {
                arm(cx - unit * 8f, cx - unit * 15f, -1f)
                arm(cx + unit * 8f, cx + unit * 15f, -1f)
                drawRoundRect(Color.White, Offset(cx - unit * 3f, headY - unit * 16f), androidx.compose.ui.geometry.Size(unit * 6f, unit * 6f), androidx.compose.ui.geometry.CornerRadius(unit))
            }
            else -> {
                arm(cx - unit * 8f, cx - unit * 13f, 2f)
                arm(cx + unit * 8f, cx + unit * 13f, 2f)
            }
        }
        if (activity == MascotActivity.WEATHER) {
            val umbrella = Path().apply {
                moveTo(cx - unit * 12f, headY - unit * 12f)
                quadraticTo(cx, headY - unit * 25f, cx + unit * 12f, headY - unit * 12f)
                moveTo(cx, headY - unit * 17f); lineTo(cx, headY - unit * 7f)
            }
            drawPath(umbrella, Color.White, style = line)
        }
        if (activity == MascotActivity.CHARGING) {
            val bolt = Path().apply {
                moveTo(cx + unit * 13f, headY - unit * 9f)
                lineTo(cx + unit * 9f, headY - unit * 2f)
                lineTo(cx + unit * 14f, headY - unit * 2f)
                lineTo(cx + unit * 10f, headY + unit * 5f)
            }
            drawPath(bolt, Color(0xFFFFF176), style = line)
        }
    }
}

enum class MascotActivity { IDLE, MUSIC, CHARGING, INCOMING_CALL, ONGOING_CALL, DELIVERY, NOTIFICATION, DRAG, WEATHER }
