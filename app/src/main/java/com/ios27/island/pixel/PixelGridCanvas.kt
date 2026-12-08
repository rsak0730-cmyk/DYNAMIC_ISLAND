package com.ios27.island.pixel

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.sin

@Composable
fun PixelGridCanvas(
    modifier: Modifier = Modifier,
    color: Color,
    cellSize: Dp = 3.dp,
    gap: Dp = 1.dp,
    mode: PixelAnimationKind,
    progress: Float = 0.5f,
    amplitude: Float = 0.55f,
    tilt: Float = 0f,
    sprite: List<String>? = null,
    columns: Int = 32,
    rows: Int = 8
) {
    val transition = rememberInfiniteTransition(label = "pixelMatrix")
    val phase = transition.animateFloat(
        initialValue = 0f,
        targetValue = (2.0 * Math.PI).toFloat(),
        animationSpec = infiniteRepeatable(tween(1700, easing = LinearEasing), RepeatMode.Restart),
        label = "pixelPhase"
    )
    Canvas(
        modifier = modifier.fillMaxSize().clip(RoundedCornerShape(50))
    ) {
        drawPixelGrid(
            color = color,
            cellSizePx = cellSize.toPx(),
            gapPx = gap.toPx(),
            mode = mode,
            progress = progress.coerceIn(0f, 1f),
            amplitude = amplitude.coerceIn(0f, 1f),
            tilt = tilt.coerceIn(-1f, 1f),
            phase = phase,
            sprite = sprite,
            columns = columns.coerceIn(1, 64),
            rows = rows.coerceIn(1, 24)
        )
    }
}

private fun DrawScope.drawPixelGrid(
    color: Color,
    cellSizePx: Float,
    gapPx: Float,
    mode: PixelAnimationKind,
    progress: Float,
    amplitude: Float,
    tilt: Float,
    phase: State<Float>,
    sprite: List<String>?,
    columns: Int,
    rows: Int
) {
    val step = cellSizePx + gapPx
    if (step <= 0f) return
    val phaseNow = phase.value // Snapshot read in draw phase: invalidates this canvas draw, not the parent composition.
    val fitX = size.width / (columns * step)
    val fitY = size.height / (rows * step)
    val scale = minOf(1f, fitX, fitY)
    val cell = cellSizePx * scale
    val spacing = gapPx * scale
    val totalW = columns * (cell + spacing) - spacing
    val totalH = rows * (cell + spacing) - spacing
    val originX = (size.width - totalW) / 2f
    val originY = (size.height - totalH) / 2f
    val bayer = arrayOf(intArrayOf(0, 8, 2, 10), intArrayOf(12, 4, 14, 6), intArrayOf(3, 11, 1, 9), intArrayOf(15, 7, 13, 5))
    val spriteRows = sprite

    for (row in 0 until rows) for (column in 0 until columns) {
        val x = originX + column * (cell + spacing)
        val y = originY + row * (cell + spacing)
        val nx = (column + 0.5f) / columns
        val ny = (row + 0.5f) / rows
        val activity = when (mode) {
            PixelAnimationKind.EQUALIZER -> {
                val bar = floor(column * 8f / columns).toInt()
                val barPhase = phaseNow + bar * 0.72f
                val barLevel = ((0.2f + 0.8f * amplitude) * (0.35f + 0.65f * (0.5f + 0.5f * sin(barPhase)))).coerceIn(0.08f, 1f)
                ny >= 1f - barLevel
            }
            PixelAnimationKind.CHARGE_FILL -> {
                val wave = 0.035f * sin(nx * 16f + phaseNow) + tilt * (nx - 0.5f) * 0.12f
                ny >= 1f - progress + wave
            }
            PixelAnimationKind.MATRIX_RAIN -> {
                val head = ((phaseNow / (2f * Math.PI.toFloat()) + column * 0.173f) % 1f)
                val distance = (ny - head + 1f) % 1f
                distance < 0.18f && (column + row * 3) % 2 == 0
            }
            PixelAnimationKind.WAVEFORM -> {
                val wave = 0.5f + sin(nx * 18f + phaseNow) * (0.12f + amplitude * 0.32f)
                abs(ny - wave) < 0.13f
            }
            PixelAnimationKind.FIREWORKS -> {
                val dx = nx - 0.5f
                val dy = ny - 0.45f
                val angle = Math.atan2(dy.toDouble(), dx.toDouble()).toFloat()
                val ray = abs(sin(angle * 6f + phaseNow * 0.3f)) < 0.14f
                val radius = kotlin.math.sqrt(dx * dx + dy * dy)
                ray && radius in 0.16f..(0.22f + 0.18f * (0.5f + 0.5f * sin(phaseNow)))
            }
            PixelAnimationKind.DITHER -> bayer[row % 4][column % 4] / 16f < progress
            PixelAnimationKind.SCANLINE -> {
                val squash = (0.06f + 0.94f * abs(sin(phaseNow * 0.5f))).coerceIn(0.06f, 1f)
                abs(ny - 0.5f) < squash * 0.5f && (row % 2 == 0 || squash > 0.8f)
            }
        }
        val lit = spriteRows?.let { rowsData ->
            val sy = (row * rowsData.size / rows).coerceIn(0, rowsData.lastIndex)
            val line = rowsData[sy]
            val sx = (column * line.length / columns).coerceIn(0, line.lastIndex)
            line[sx] == '1'
        } ?: activity
        if (!lit) continue
        val edgeFade = (1f - max(abs(nx - 0.5f) * 1.6f, abs(ny - 0.5f) * 1.5f)).coerceIn(0.25f, 1f)
        drawRoundRect(
            color = color.copy(alpha = (0.2f + amplitude * 0.43f) * edgeFade),
            topLeft = Offset(x, y),
            size = Size(cell, cell),
            cornerRadius = CornerRadius(cell * 0.16f)
        )
    }
}
