package com.ios27.island.ui.island

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.sin

/** Crisp, shader-free LED matrix glyphs and activity meters for OLED-black capsules. */
@Composable
fun DotMatrixAnimations(
    modifier: Modifier = Modifier,
    kind: String = "equalizer",
    progress: Float = 0.55f,
    tint: Color = Color(0xFF6DE8C3),
    label: String? = null,
    paused: Boolean = false
) {
    var phase by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(kind, paused) {
        while (true) { if (!paused) phase += 0.10f; delay(16L) }
    }
    Box(modifier) {
        Canvas(Modifier.fillMaxSize()) {
            val cell = (size.minDimension / 16f).coerceAtLeast(2f)
            val radius = cell * 0.28f
            val gap = cell * 0.55f
            val cols = (size.width / (cell + gap)).toInt().coerceAtLeast(1)
            val rows = (size.height / (cell + gap)).toInt().coerceAtLeast(1)
            when (kind) {
                "equalizer" -> {
                    val bars = 7
                    for (x in 0 until bars) {
                        val height = (rows * (0.25f + 0.65f * (0.5f + 0.5f * sin(phase + x * 0.72f)))).toInt().coerceIn(1, rows)
                        for (y in 0 until height) drawCircle(tint, radius, Offset((size.width * (x + 1) / (bars + 1)), size.height - (y + 0.7f) * (cell + gap)))
                    }
                }
                "bolt" -> {
                    val points = listOf(0.58f to 0.08f, 0.30f to 0.53f, 0.51f to 0.53f, 0.39f to 0.92f, 0.74f to 0.42f, 0.53f to 0.42f)
                    points.forEach { (x, y) -> drawCircle(tint, radius * 1.15f, Offset(size.width * x, size.height * y)) }
                    val fill = (progress.coerceIn(0f, 1f) * cols).toInt()
                    for (x in 0 until fill) for (y in 0 until 2) drawCircle(tint.copy(alpha = 0.55f), radius, Offset(size.width * (x + 1) / (cols + 1), size.height * (0.88f + y * 0.06f)))
                }
                "digits" -> {
                    val glyphs = mapOf(
                        '0' to listOf("111", "101", "101", "101", "111"), '1' to listOf("010", "110", "010", "010", "111"),
                        '2' to listOf("111", "001", "111", "100", "111"), '3' to listOf("111", "001", "111", "001", "111"),
                        '4' to listOf("101", "101", "111", "001", "001"), '5' to listOf("111", "100", "111", "001", "111"),
                        '6' to listOf("111", "100", "111", "101", "111"), '7' to listOf("111", "001", "010", "010", "010"),
                        '8' to listOf("111", "101", "111", "101", "111"), '9' to listOf("111", "101", "111", "001", "111")
                    )
                    val digits = label.orEmpty()
                    val cellSize = (minOf(size.height / 6f, size.width / (digits.length.coerceAtLeast(1) * 4f))).coerceAtLeast(1f)
                    val stepX = cellSize * 4f
                    val startX = (size.width - digits.length * stepX + cellSize) / 2f
                    digits.forEachIndexed { index, digit ->
                        val glyph = glyphs[digit] ?: return@forEachIndexed
                        glyph.forEachIndexed { row, pattern ->
                            pattern.forEachIndexed { col, bit -> if (bit == '1') drawCircle(tint, cellSize * 0.36f, Offset(startX + index * stepX + col * cellSize, size.height * (row + 0.5f) / 5f)) }
                        }
                    }
                }
                "disconnect" -> {
                    val cx = size.width / 2f; val cy = size.height / 2f
                    for (i in -3..3) {
                        drawCircle(tint, radius, Offset(cx + i * (cell + gap), cy))
                        drawCircle(tint, radius, Offset(cx, cy + i * (cell + gap)))
                    }
                }
                "walk" -> {
                    val stride = (phase * 0.16f) % 1f
                    for (i in 0..2) drawCircle(tint.copy(alpha = if (i == stride.toInt()) 1f else 0.5f), radius, Offset(size.width * (0.25f + i * 0.25f), size.height * (0.45f + 0.12f * sin(phase + i))))
                }
                "sonar" -> {
                    val cx = size.width / 2f; val cy = size.height / 2f
                    repeat(3) { ring ->
                        val r = size.minDimension * (((phase * 0.06f + ring / 3f) % 1f) * 0.48f)
                        drawCircle(tint.copy(alpha = (1f - r / (size.minDimension * 0.5f)).coerceIn(0f, 1f)), r, Offset(cx, cy), style = Stroke(width = cell * 0.8f))
                    }
                    drawCircle(tint, radius, Offset(cx, cy))
                }
                "earbuds" -> {
                    val dock = (0.5f + 0.5f * sin(phase * 0.6f)).coerceIn(0f, 1f)
                    val leftX = size.width * (0.18f + 0.27f * dock)
                    val rightX = size.width * (0.82f - 0.27f * dock)
                    drawCircle(tint, radius * 1.4f, Offset(leftX, size.height * 0.42f))
                    drawCircle(tint, radius * 1.4f, Offset(rightX, size.height * 0.42f))
                    drawLine(tint.copy(alpha = 0.55f), Offset(leftX, size.height * 0.5f), Offset(rightX, size.height * 0.5f), cell, cap = StrokeCap.Round)
                    drawCircle(tint, radius * 1.3f, Offset(size.width * 0.5f, size.height * 0.5f), style = Stroke(width = cell))
                }
                "call" -> {
                    val cx = size.width / 2f; val cy = size.height / 2f
                    for (ring in 0..2) {
                        val wave = (phase * 0.12f + ring / 3f) % 1f
                        val radiusRing = size.minDimension * (0.12f + 0.34f * wave)
                        drawCircle(tint.copy(alpha = 0.78f * (1f - wave)), radiusRing, Offset(cx, cy), style = Stroke(width = cell * 1.15f, cap = StrokeCap.Round))
                    }
                    drawCircle(tint, radius * 1.2f, Offset(cx, cy))
                }
                "progress", "timer" -> {
                    val active = (cols * progress.coerceIn(0f, 1f)).toInt()
                    for (x in 0 until cols) for (y in 0 until rows.coerceAtMost(2)) {
                        drawCircle(if (x < active) tint else tint.copy(alpha = 0.16f), radius, Offset((x + 0.5f) * (cell + gap), size.height / 2f + (y - 0.5f) * (cell + gap)))
                    }
                }
                "check" -> {
                    val p = progress.coerceIn(0f, 1f)
                    val start = Offset(size.width * 0.18f, size.height * 0.52f)
                    val bend = Offset(size.width * 0.42f, size.height * 0.76f)
                    val end = Offset(size.width * 0.84f, size.height * 0.22f)
                    if (p <= 0.5f) drawLine(tint, start, Offset(start.x + (bend.x - start.x) * p * 2f, start.y + (bend.y - start.y) * p * 2f), strokeWidth = cell * 1.5f, cap = StrokeCap.Round)
                    else {
                        drawLine(tint, start, bend, strokeWidth = cell * 1.5f, cap = StrokeCap.Round)
                        val q = (p - 0.5f) * 2f
                        drawLine(tint, bend, Offset(bend.x + (end.x - bend.x) * q, bend.y + (end.y - bend.y) * q), strokeWidth = cell * 1.5f, cap = StrokeCap.Round)
                    }
                }
                "muted" -> {
                    val cx = size.width * 0.5f; val cy = size.height * 0.5f
                    for (i in 0..4) drawCircle(tint.copy(alpha = 1f - i * 0.16f), radius, Offset(cx - 2 * cell + i * cell, cy))
                }
                else -> {
                    label?.forEachIndexed { index, char ->
                        val bits = char.code
                        for (bit in 0..4) if ((bits shr bit) and 1 == 1) drawCircle(tint, radius, Offset(size.width * (index + 0.5f) / (label.length.coerceAtLeast(1)), size.height * (bit + 1) / 6f))
                    }
                }
            }
        }
    }
}
