package com.ios27.island.ui.island

import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import com.ios27.island.data.ChargingPhase
import com.ios27.island.data.DeviceTelemetry
import com.ios27.island.shaders.LiquidGlassChargingShader
import kotlin.math.PI
import kotlin.math.ceil
import kotlin.math.min
import kotlin.math.sin
import java.util.Locale

@Composable
fun ChargingAnimationPill(telemetry: DeviceTelemetry, compact: Boolean = false, modifier: Modifier = Modifier) {
    val shape = RoundedCornerShape(if (compact) 22.dp else 28.dp)
    val levelTarget = if (telemetry.chargingPhase == ChargingPhase.UNPLUGGING) 0f else telemetry.batteryPercent / 100f
    val liquidLevel by animateFloatAsState(
        targetValue = levelTarget.coerceIn(0f, 1f),
        animationSpec = tween(if (telemetry.chargingPhase == ChargingPhase.UNPLUGGING) 1450 else 520),
        label = "chargeLiquidLevel"
    )
    val shockTarget = if (telemetry.chargingPhase == ChargingPhase.PLUGGING) 1f else 0f
    val shockProgress by animateFloatAsState(shockTarget, tween(900), label = "chargingShockwave")
    val time = rememberInfiniteTransition(label = "chargeVialMotion")
    val phase by time.animateFloat(0f, (2f * PI).toFloat(), infiniteRepeatable(tween(2300, easing = LinearEasing)), label = "chargeWavePhase")
    val particlePhase by time.animateFloat(0f, 1f, infiniteRepeatable(tween(1300, easing = LinearEasing)), label = "chargeParticles")
    val rim = Color(telemetry.rimColorHex)
    val density = LocalDensity.current
    varSizeOnChange(rim, telemetry, modifier, shape, compact, liquidLevel, shockProgress, phase, particlePhase, density.density)
}

@Composable
private fun varSizeOnChange(
    rim: Color,
    telemetry: DeviceTelemetry,
    modifier: Modifier,
    shape: RoundedCornerShape,
    compact: Boolean,
    liquidLevel: Float,
    shockProgress: Float,
    phase: Float,
    particlePhase: Float,
    density: Float
) {
    val shader = remember {
        if (Build.VERSION.SDK_INT >= 33) runCatching { LiquidGlassChargingShader() }.getOrNull() else null
    }
    val height = if (compact) 42.dp else 58.dp
    val glassModifier = modifier
        .fillMaxWidth()
        .height(height)
        .clip(shape)
        .background(Brush.linearGradient(listOf(Color(0xF20A121B), Color(0xE90B171B), rim.copy(alpha = 0.20f))))
        .onSizeChanged { size: IntSize ->
            if (Build.VERSION.SDK_INT >= 33) shader?.update(
                size.width.toFloat(), size.height.toFloat(),
                phase, telemetry.chargeWatts, telemetry.batteryTemperatureC,
                telemetry.rollDegrees / 32f, rim
            )
        }
        .graphicsLayer {
            if (Build.VERSION.SDK_INT >= 33 && shader != null) renderEffect = shader.renderEffect
        }

    Row(
        modifier = glassModifier.padding(horizontal = if (compact) 8.dp else 12.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(if (compact) 6.dp else 10.dp)
    ) {
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.Center) {
            val isUnplugging = telemetry.chargingPhase == ChargingPhase.UNPLUGGING
            val title = when (telemetry.chargingPhase) {
                ChargingPhase.HEALTH_CAP -> "80% Health Cap"
                ChargingPhase.FULL -> "Fully Charged"
                ChargingPhase.UNPLUGGING -> telemetry.chargeSummary ?: "Charger unplugged"
                else -> if (telemetry.chargeWatts >= 15f) "Fast Charging" else "Charging"
            }
            Text(title, color = if (telemetry.batteryTemperatureC > 39f) Color(0xFFFCD34D) else Color.White, fontWeight = FontWeight.SemiBold, fontSize = if (compact) 10.sp else 12.sp, maxLines = 1)
            if (!isUnplugging) {
                val watts = String.format(Locale.US, "%.1fW  •  %d%%", telemetry.chargeWatts, telemetry.batteryPercent)
                val thermal = if (telemetry.batteryTemperatureC > 39f) "  •  %.1f°C".format(Locale.US, telemetry.batteryTemperatureC) else ""
                Text(watts + thermal, color = rim, fontSize = if (compact) 9.sp else 11.sp, fontFamily = FontFamily.Monospace, maxLines = 1)
            } else {
                Text("Charge session complete", color = rim, fontSize = 9.sp, maxLines = 1)
            }
        }
        Canvas(Modifier.weight(0.85f).height(if (compact) 30.dp else 42.dp)) {
            val w = size.width
            val h = size.height
            val vialWidth = w * 0.67f
            val pad = 2.dp.toPx()
            val level = liquidLevel.coerceIn(0f, 1f)
            val waveBase = h - pad - (h - pad * 2) * level
            val tilt = telemetry.tiltX * 3.dp.toPx()
            val vialTop = pad
            val vialBottom = h - pad
            val clipPath = Path().apply {
                addRoundRect(androidx.compose.ui.geometry.RoundRect(0f, vialTop, vialWidth, vialBottom, androidx.compose.ui.geometry.CornerRadius(h * 0.26f)))
            }
            drawContext.canvas.save()
            drawContext.canvas.clipPath(clipPath)
            if (level > 0.001f) {
                val liquid = Path().apply {
                    moveTo(0f, waveBase + tilt)
                    var x = 0f
                    while (x <= vialWidth) {
                        val waveY = waveBase + tilt * (x / vialWidth - 0.5f) +
                            sin((x / vialWidth * 2.0 * PI + phase).toFloat()) * (1.1.dp.toPx()) +
                            sin((x / vialWidth * 4.0 * PI - phase * 1.25f).toFloat()) * (0.45.dp.toPx())
                        lineTo(x, waveY)
                        x += 3.dp.toPx()
                    }
                    lineTo(vialWidth, vialBottom)
                    lineTo(0f, vialBottom)
                    close()
                }
                drawPath(liquid, Brush.verticalGradient(listOf(Color(0xFF34D399).copy(alpha = 0.78f), Color(0xFF0EA5E9).copy(alpha = 0.92f))))
                repeat(5) { i ->
                    val x = vialWidth * (0.12f + i * 0.17f)
                    val travel = ((particlePhase + i * 0.19f) % 1f)
                    val y = vialBottom - travel * maxOf(2.dp.toPx(), (vialBottom - waveBase).coerceAtLeast(2.dp.toPx()))
                    drawCircle(Color.White.copy(alpha = 0.16f + 0.22f * travel), (0.7f + (i % 2) * 0.35f).dp.toPx(), Offset(x, y))
                }
            }
            drawContext.canvas.restore()
            drawRoundRect(Color.White.copy(alpha = 0.48f), topLeft = Offset(0f, vialTop), size = Size(vialWidth, vialBottom - vialTop), cornerRadius = androidx.compose.ui.geometry.CornerRadius(h * 0.26f), style = Stroke(width = 0.8.dp.toPx()))

            val center = Offset(w - (w - vialWidth) / 2f, h / 2f)
            val radius = min((w - vialWidth) * 0.39f, h * 0.40f)
            val segmentsLit = ceil(level * 5f).toInt().coerceIn(0, 5)
            repeat(5) { index ->
                val color = if (index < segmentsLit) rim else Color.White.copy(alpha = 0.16f)
                drawArc(color, -90f + index * 72f, 54f, false, topLeft = Offset(center.x - radius, center.y - radius), size = Size(radius * 2, radius * 2), style = Stroke(width = 1.5.dp.toPx(), cap = androidx.compose.ui.graphics.StrokeCap.Round))
            }
            val bolt = Path().apply {
                moveTo(center.x + radius * 0.12f, center.y - radius * 0.58f)
                lineTo(center.x - radius * 0.32f, center.y + radius * 0.06f)
                lineTo(center.x - radius * 0.02f, center.y + radius * 0.06f)
                lineTo(center.x - radius * 0.17f, center.y + radius * 0.55f)
                lineTo(center.x + radius * 0.33f, center.y - radius * 0.11f)
                lineTo(center.x + radius * 0.05f, center.y - radius * 0.11f)
                close()
            }
            drawPath(bolt, Color(0xFFFDE68A))

            if (shockProgress > 0f && telemetry.chargingPhase == ChargingPhase.PLUGGING) {
                val shockRadius = shockProgress * min(w, h) * 0.55f
                drawCircle(rim.copy(alpha = (1f - shockProgress) * 0.68f), shockRadius, center, style = Stroke(width = 1.5.dp.toPx()))
            }
            if (telemetry.chargingPhase == ChargingPhase.HEALTH_CAP || telemetry.chargingPhase == ChargingPhase.FULL) {
                repeat(12) { i ->
                    val angle = (i * 30f + particlePhase * 360f) * (PI / 180f)
                    val rr = radius * (0.8f + 0.4f * ((i % 3) / 2f))
                    val point = Offset(center.x + kotlin.math.cos(angle).toFloat() * rr, center.y + kotlin.math.sin(angle).toFloat() * rr)
                    drawCircle(Color(0xFFFDE68A).copy(alpha = 0.4f + 0.5f * (i % 2)), (0.6f + (i % 3) * 0.25f).dp.toPx(), point)
                }
            }
        }
    }
}
