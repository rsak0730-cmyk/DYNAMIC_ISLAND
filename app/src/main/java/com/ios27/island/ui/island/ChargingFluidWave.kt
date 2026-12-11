package com.ios27.island.ui.island

import androidx.compose.foundation.Canvas
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import kotlinx.coroutines.delay
import kotlin.math.sin

/** Compact battery fill with a gentle animated waterline and exact percentage width. */
@Composable
fun ChargingFluidWave(modifier: Modifier = Modifier, percent: Int, connected: Boolean) {
    var phase by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(connected) { while (connected) { phase += 0.24f; delay(38L) } }
    val tint = if (connected) Color(0xFF38D996) else Color(0xFFFFB54F)
    Canvas(modifier) {
        val fraction = percent.coerceIn(0, 100) / 100f
        val fillWidth = size.width * fraction
        drawRoundRect(Color(0xFF26302D), topLeft = Offset.Zero, size = Size(size.width, size.height), cornerRadius = androidx.compose.ui.geometry.CornerRadius(size.height / 2f))
        if (fillWidth > 0f) {
            val level = size.height * (1f - fraction)
            val wave = Path().apply {
                moveTo(0f, size.height)
                lineTo(0f, level + size.height * 0.07f * sin(phase))
                cubicTo(fillWidth * 0.30f, level - size.height * 0.08f, fillWidth * 0.70f, level + size.height * 0.08f, fillWidth, level)
                lineTo(fillWidth, size.height)
                close()
            }
            drawPath(wave, tint)
        }
        drawRoundRect(Color.White.copy(alpha = 0.38f), topLeft = Offset(0.7f, 0.7f), size = Size(size.width - 1.4f, size.height - 1.4f), cornerRadius = androidx.compose.ui.geometry.CornerRadius(size.height / 2f), style = Stroke(width = 1.4f))
    }
}
