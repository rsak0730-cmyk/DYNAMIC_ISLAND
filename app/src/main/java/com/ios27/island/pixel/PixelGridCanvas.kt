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
import androidx.compose.runtime.mutableFloatStateOf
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
    animate: Boolean = true,
    columns: Int = 32,
    rows: Int = 8
) {
    val phase: State<Float> = if (animate) {
        val transition = rememberInfiniteTransition(label = "pixelMatrix")
        transition.animateFloat(
            initialValue = 0f,
            targetValue = (2.0 * Math.PI).toFloat(),
            animationSpec = infiniteRepeatable(tween(1700, easing = LinearEasing), RepeatMode.Restart),
            label = "pixelPhase"
        )
    } else remember { mutableFloatStateOf(0f) }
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
            PixelAnimationKind.RIPPLE -> {
                val radius = kotlin.math.sqrt((nx - 0.5f) * (nx - 0.5f) + (ny - 0.5f) * (ny - 0.5f))
                abs((radius * 3.2f - phaseNow / (2f * Math.PI.toFloat()) * 2f) % 1f) < 0.12f
            }
            PixelAnimationKind.WEATHER -> {
                val seed = (column * 17 + row * 31) % 19
                val fall = (phaseNow * 0.12f + seed * 0.071f) % 1f
                (abs(nx - (seed / 19f + 0.12f * fall)) < 0.035f && abs(ny - fall) < 0.11f) ||
                    (row == rows - 1 && (column + seed) % 5 == 0)
            }
            PixelAnimationKind.DNA_HELIX -> {
                val strandA = 0.5f + 0.31f * sin(nx * 18f + phaseNow)
                val strandB = 0.5f - 0.31f * sin(nx * 18f + phaseNow)
                abs(ny - strandA) < 0.12f || abs(ny - strandB) < 0.12f ||
                    (column % 4 == 0 && ny in minOf(strandA, strandB)..maxOf(strandA, strandB))
            }
            PixelAnimationKind.SONAR -> {
                val dx = nx - 0.5f; val dy = ny - 0.5f
                val radius = kotlin.math.sqrt(dx * dx + dy * dy)
                val angle = kotlin.math.atan2(dy, dx)
                val sweep = phaseNow % (2f * Math.PI.toFloat())
                radius < 0.46f && (abs(sin(angle - sweep)) < 0.16f || (column * 13 + row * 7) % 23 == 0 && abs(sin(angle - sweep)) < 0.55f)
            }
            PixelAnimationKind.ECG, PixelAnimationKind.HEARTBEAT -> {
                val pulse = abs(sin(phaseNow * 1.25f))
                val peak = if (nx in 0.43f..0.53f) 0.27f else if (nx in 0.53f..0.62f) 0.70f else 0.5f
                if (mode == PixelAnimationKind.HEARTBEAT) {
                    val dx = (nx - 0.5f) * 1.7f; val dy = (ny - 0.48f) * 1.7f
                    val heart = (dx * dx + dy * dy - 1f).let { it * it * it - dx * dx * dy * dy * dy } <= 0f
                    heart && (row + column) % 2 == 0 && pulse > 0.28f
                } else abs(ny - peak) < 0.11f || (nx in 0.43f..0.62f && abs(ny - (0.5f - 0.3f * pulse)) < 0.12f)
            }
            PixelAnimationKind.SKYLINE -> {
                val building = (column * 7 + 3) % 11
                ny > 1f - (0.25f + building / 15f) && (row + column * 3) % 3 != 0
            }
            PixelAnimationKind.STARFIELD -> {
                val dx = nx - 0.5f; val dy = ny - 0.5f
                val radius = kotlin.math.sqrt(dx * dx + dy * dy)
                val streak = (column * 11 + row * 17) % 29
                radius > 0.1f && streak < 4 && ((phaseNow * (0.15f + radius) + streak) % 1f) < 0.22f
            }
            PixelAnimationKind.OCEAN_TIDE -> {
                val waveY = 0.60f + 0.16f * sin(nx * 11f + phaseNow) + 0.08f * sin(nx * 19f - phaseNow * 0.7f)
                ny > waveY && (row + column) % 3 != 0
            }
            PixelAnimationKind.SPECTROGRAM -> {
                val band = (column * 13 + row * 7) % 17 / 17f
                ny > 1f - (0.18f + amplitude * 0.72f * (0.5f + 0.5f * sin(phaseNow + band * 8f)))
            }
            PixelAnimationKind.TESLA_ARC -> {
                val boltX = 0.12f + 0.76f * ny + 0.06f * sin(ny * 37f + phaseNow * 3f)
                abs(nx - boltX) < 0.07f && (row * 7 + column) % 3 != 0
            }
            PixelAnimationKind.SOLAR_GRID -> {
                val shimmer = (nx + ny * 0.4f - phaseNow * 0.08f) % 0.32f
                shimmer < 0.07f || (column % 5 == 0 && row % 3 == 0)
            }
            PixelAnimationKind.VOLUME_STEPS -> {
                val steps = ((nx * 15f).toInt() + 1) / 15f
                ny > 1f - steps && nx < 0.15f + amplitude * 0.8f
            }
            PixelAnimationKind.MORSE -> {
                val cell = (phaseNow * 2.4f + column / 3f) % 8f
                (cell < 0.25f || cell in 0.7f..1.45f || cell in 2.0f..2.3f) && abs(ny - 0.5f) < 0.22f
            }
            PixelAnimationKind.THOUGHT_BUBBLE -> {
                val bob = (phaseNow * 0.12f + column * 0.17f) % 1f
                val dx = nx - (0.30f + (column % 5) * 0.09f)
                val dy = ny - (1f - bob)
                dx * dx + dy * dy < 0.014f
            }
            PixelAnimationKind.NAVIGATION -> {
                val center = columns / 2
                (column == center && row in rows / 3..rows - 2) ||
                    (row in 1..rows / 2 && abs(column - center) <= row / 2)
            }
            PixelAnimationKind.WI_FI_PULSE -> {
                val dx = nx - 0.5f; val dy = ny - 0.85f
                val radius = kotlin.math.sqrt(dx * dx + dy * dy)
                val ring = (phaseNow * 0.12f + 0.15f) % 0.65f
                radius in (ring - 0.05f)..(ring + 0.05f) && dy < 0f || (dx * dx + dy * dy < 0.006f)
            }
            PixelAnimationKind.BATTERY_SHIELD -> {
                val edge = nx < 0.13f || nx > 0.87f || ny < 0.16f || ny > 0.84f
                edge && (column + row) % 2 == 0 || (progress > 0.8f && (row + column * 2) % 5 == 0)
            }
            PixelAnimationKind.PIXEL_SNAKE -> {
                val path = ((phaseNow * 1.8f).toInt() + column + row * 2) % (columns + rows)
                abs(column - path) <= 1 && (row == rows / 2 || row == rows / 2 + 1)
            }
            PixelAnimationKind.CHECKERBOARD -> (row + column + (phaseNow * 2f).toInt()) % 2 == 0 && progress > 0.35f
            PixelAnimationKind.TETRIS_FILL -> {
                val filled = (progress * rows).toInt()
                val fall = ((phaseNow * 1.5f + column * 0.17f) % 1f)
                row >= rows - filled || (row == (fall * rows).toInt() && column % 3 != 0)
            }
            PixelAnimationKind.HOURGLASS -> {
                val half = if (ny < 0.5f) ny * 2f else (1f - ny) * 2f
                abs(nx - 0.5f) < half * 0.38f && ((ny < 0.5f && (column + row) % 3 == 0) || (ny >= 0.5f && ny > 0.65f))
            }
            PixelAnimationKind.SOUNDWAVE_BRIDGE -> {
                val packet = (nx * 2f + phaseNow * 0.12f) % 1f
                abs(nx - packet) < 0.055f && abs(ny - (0.5f + 0.22f * sin(nx * 17f + phaseNow))) < 0.18f
            }
            PixelAnimationKind.PIXEL_FLAME, PixelAnimationKind.CAMPFIRE -> {
                val tongue = (column * 13 + row * 7) % 11 / 11f
                ny > 0.35f + 0.22f * sin(nx * 25f + phaseNow * 2f + tongue * 8f) && ny > 0.5f
            }
            PixelAnimationKind.LAVA_LAMP -> {
                val blobA = (nx - (0.5f + 0.22f * sin(phaseNow * 0.45f))) / 0.27f
                val blobB = (ny - (0.5f + 0.23f * sin(phaseNow * 0.37f + nx * 4f))) / 0.42f
                blobA * blobA + blobB * blobB < 1f
            }
            PixelAnimationKind.LASER_BEAMS -> {
                val beam = (nx - ny * 0.85f + phaseNow * 0.07f) % 0.55f
                abs(beam) < 0.035f || abs(beam - 0.27f) < 0.025f
            }
            PixelAnimationKind.METRONOME -> {
                val swing = 0.5f + 0.34f * sin(phaseNow * 1.6f)
                ny > 0.18f && abs(nx - (0.5f + (swing - 0.5f) * (0.9f - ny))) < 0.045f
            }
            PixelAnimationKind.MUSICAL_NOTES -> {
                val drift = (phaseNow * 0.1f + column * 0.21f) % 1f
                abs(nx - ((column * 7 % columns) / columns.toFloat())) < 0.045f && abs(ny - (1f - drift)) < 0.08f
            }
            PixelAnimationKind.STADIUM_WAVE -> {
                val front = (phaseNow * 0.13f) % 1f
                val local = (0.5f + 0.5f * sin((nx - front) * 12f))
                ny > 1f - local * (0.25f + amplitude * 0.65f)
            }
            PixelAnimationKind.PIANO_ROLL -> {
                val lane = (column * 5 + 2) % 9
                val falling = (phaseNow * 0.15f + lane * 0.13f) % 1f
                abs(ny - falling) < 0.12f && column % 4 != 0
            }
            PixelAnimationKind.WIND_TURBINE -> {
                val dx = nx - 0.5f; val dy = ny - 0.5f
                val angle = kotlin.math.atan2(dy, dx)
                val blade = (angle + phaseNow * 1.8f) % (Math.PI.toFloat() / 2f)
                kotlin.math.sqrt(dx * dx + dy * dy) < 0.46f && abs(blade) < 0.10f
            }
            PixelAnimationKind.WARP_CORE -> {
                val dx = nx - 0.5f; val dy = ny - 0.5f
                val radius = kotlin.math.sqrt(dx * dx + dy * dy)
                abs((radius * 5f + phaseNow * 0.16f) % 0.42f) < 0.08f
            }
            PixelAnimationKind.WELDING_SPARKS -> {
                val seed = (column * 19 + row * 11) % 23
                val fall = (phaseNow * 0.22f + seed * 0.041f) % 1f
                abs(nx - (0.5f + (seed - 11) * 0.025f * fall)) < 0.045f && abs(ny - fall) < 0.09f
            }
            PixelAnimationKind.NEON_TUBE -> {
                val edge = nx < 0.12f || nx > 0.88f || ny < 0.2f || ny > 0.8f
                edge && (nx * 3f + ny * 2f + phaseNow * 0.4f) % 1f < progress.coerceAtLeast(0.2f)
            }
            PixelAnimationKind.CRYSTAL_FREEZE -> {
                val frost = (phaseNow * 0.08f) % 1f
                nx + ny < frost * 1.8f && (column * 3 + row * 5) % 4 != 0
            }
            PixelAnimationKind.QR_ASSEMBLY -> {
                val threshold = ((column * 17 + row * 31) % 97) / 97f
                threshold < (progress * 0.85f + ((phaseNow * 0.12f) % 0.15f))
            }
            PixelAnimationKind.SHUTTER -> {
                val dx = nx - 0.5f; val dy = ny - 0.5f
                val radius = kotlin.math.sqrt(dx * dx + dy * dy)
                radius > 0.12f && radius < 0.47f && abs(sin(kotlin.math.atan2(dy, dx) * 4f)) > 0.45f
            }
            PixelAnimationKind.DOMINO -> {
                val fall = (phaseNow * 0.75f - nx * 5f) % (2f * Math.PI.toFloat())
                abs(ny - (0.82f - abs(sin(fall)) * 0.42f)) < 0.1f && column % 2 == 0
            }
            PixelAnimationKind.ORIGAMI -> (abs(nx - ny) < 0.09f || abs((1f - nx) - ny) < 0.09f) && progress > 0.2f
            PixelAnimationKind.BLINDS -> row % 2 == 0 && ((phaseNow * 0.3f + nx) % 1f) < progress
            PixelAnimationKind.RGB_GLITCH -> {
                val stripe = (row + (phaseNow * 4f).toInt()) % 5
                stripe == 0 && ((column + row) % 3 != 0 || abs(sin(phaseNow * 9f)) > 0.65f)
            }
            PixelAnimationKind.SMOKE_PUFF -> {
                val seed = (column * 7 + row * 13) % 17
                val rise = (phaseNow * 0.09f + seed * 0.059f) % 1f
                val center = 0.18f + (seed % 7) * 0.1f + 0.08f * sin(phaseNow + seed)
                abs(nx - center) < rise * 0.12f && abs(ny - (1f - rise)) < 0.12f
            }
            PixelAnimationKind.PIXEL_HEART -> {
                val dx = (nx - 0.5f) * 2f; val dy = (ny - 0.48f) * 2f
                val heartExpr = (dx * dx + dy * dy - 1f)
                heartExpr * heartExpr * heartExpr - dx * dx * dy * dy * dy <= 0f &&
                    abs(sin(phaseNow * 1.6f)) > 0.22f
            }
            PixelAnimationKind.PACMAN -> {
                val travel = (phaseNow * 0.14f) % 1f
                val dx = nx - travel; val dy = ny - 0.5f
                val mouth = abs(kotlin.math.atan2(dy, dx)) < (0.55f + 0.35f * abs(sin(phaseNow * 3f)))
                dx * dx + dy * dy < 0.11f && mouth || (abs(ny - 0.5f) < 0.08f && nx > travel + 0.15f && (column % 5 == 0))
            }
            PixelAnimationKind.ENVELOPE -> {
                val fold = (phaseNow * 0.18f) % 1f
                abs(nx - 0.5f) < 0.43f && abs(ny - 0.5f) < 0.35f &&
                    (abs(ny - (0.5f + abs(nx - 0.5f) * (0.25f + fold * 0.5f))) < 0.1f || row == rows / 2)
            }
            PixelAnimationKind.BAT_SWING -> {
                val swing = sin(phaseNow * 2f)
                abs(nx - (0.45f + (ny - 0.5f) * swing * 0.7f)) < 0.06f && ny > 0.25f ||
                    (ny < 0.42f && abs(nx - 0.7f) < 0.1f && abs(sin(phaseNow * 3f)) > 0.65f)
            }
            PixelAnimationKind.RAINBOW_ECG -> {
                val pulse = (nx * 3f + phaseNow * 0.15f) % 1f
                val trace = if (pulse < 0.38f) 0.5f else if (pulse < 0.48f) 0.18f else if (pulse < 0.57f) 0.82f else 0.5f
                abs(ny - trace) < 0.13f
            }
            PixelAnimationKind.SUBWOOFER -> {
                val dx = nx - 0.5f; val dy = ny - 0.5f
                val radius = kotlin.math.sqrt(dx * dx + dy * dy)
                abs(radius - (0.18f + 0.08f * abs(sin(phaseNow * 2f)))) < 0.09f || radius < 0.08f
            }
            PixelAnimationKind.GUITAR_PLUCK -> {
                abs(ny - (0.5f + 0.18f * sin(nx * 23f + phaseNow * 4f) * (1f - nx * 0.55f))) < 0.08f
            }
            PixelAnimationKind.CITY_RAIN -> {
                val drop = ((column * 17 + 11) % 23) / 23f
                val y = (phaseNow * 0.2f + drop) % 1f
                abs(ny - y) < 0.12f && (column % 3 == 0 || row == rows - 1)
            }
            PixelAnimationKind.NEON_SIGN -> {
                val lit = abs(sin(phaseNow * 6f)) > 0.3f || phaseNow % 4f > 1.1f
                lit && (row == 1 || row == rows - 2 || column == 2 || column == columns - 3)
            }
            PixelAnimationKind.SOLAR_WAVE -> {
                val wave = (nx + phaseNow * 0.09f) % 1f
                abs(nx - wave) < 0.12f && ny > 0.15f && ny < 0.85f && (row + column) % 3 != 0
            }
            PixelAnimationKind.FUEL_RODS -> {
                val rod = column % 4 == 1
                rod && ny > 1f - progress && row % 2 == 0
            }
            PixelAnimationKind.POWER_GEMS -> {
                val cx = 0.15f + ((phaseNow * 0.12f).toInt() % 6) * 0.14f
                abs(nx - cx) < 0.08f && abs(ny - (0.5f + 0.15f * sin(phaseNow * 2f + cx * 10f))) < 0.14f
            }
            PixelAnimationKind.VOLTMETER -> {
                val needleX = 0.12f + progress * 0.76f
                abs(nx - needleX) < 0.04f && ny > 0.35f && ny < 0.75f || ny > 0.75f && (column % 3 == 0)
            }
            PixelAnimationKind.HYDRO_OVERFLOW -> {
                val surface = 0.68f - progress * 0.45f + 0.035f * sin(nx * 15f + phaseNow)
                ny > surface && (column + row) % 4 != 0 || (nx > 0.78f && ny > 0.22f && ny < 0.78f && column % 2 == 0)
            }
            PixelAnimationKind.EMBER_WINGS -> {
                val wing = abs(ny - (0.72f - abs(nx - 0.5f) * 1.3f)) < 0.12f
                wing && (column + row) % 2 == 0 && abs(sin(phaseNow)) > 0.15f
            }
            PixelAnimationKind.SHIELD_HEX -> {
                val hx = (column % 4) / 4f; val hy = (row % 3) / 3f
                (abs(hx - 0.5f) < 0.17f || abs(hy - 0.5f) < 0.18f) && (column + row) % 2 == 0
            }
            PixelAnimationKind.TYPEWRITER -> {
                val cursor = ((phaseNow * 2.2f).toInt() % columns)
                column <= cursor && ((column * 7 + row * 13) % 5 == 0 || row == rows / 2) || column == cursor
            }
            PixelAnimationKind.PAPER_PLANE -> {
                val px = (phaseNow * 0.13f) % 1f
                abs(nx - px) < 0.1f && abs(ny - (0.35f + px * 0.3f)) < 0.12f ||
                    (nx < px && abs(ny - (0.35f + px * 0.3f)) < 0.04f && column % 3 == 0)
            }
            PixelAnimationKind.NEURAL_SYNAPSE -> {
                val active = (column * 19 + row * 23) % 37
                active < 4 && abs(sin(phaseNow * 2f + active)) > 0.4f ||
                    (column % 5 == 0 && abs(ny - (0.5f + 0.2f * sin(nx * 13f + phaseNow))) < 0.08f)
            }
            PixelAnimationKind.SONIC_BOOM -> {
                val radius = abs(nx - 0.5f) * 2f
                abs(ny - 0.5f) < radius * 0.55f && radius < (phaseNow * 0.12f) % 1f
            }
            PixelAnimationKind.SPEECH_BRICKS -> {
                val build = (phaseNow * 0.12f) % 1f
                ny > 1f - build && (column + row) % 3 != 0
            }
            PixelAnimationKind.ENCRYPTION_LOCK -> {
                val body = nx in 0.3f..0.7f && ny in 0.48f..0.82f
                val arch = abs(nx - 0.5f) < 0.22f && ny in 0.22f..0.52f && (row == rows / 3 || column % 2 == 0)
                body && (row == rows / 2 || column == columns * 3 / 10 || column == columns * 7 / 10) || arch
            }
            PixelAnimationKind.TRAIN_MILESTONE -> {
                val trainX = (phaseNow * 0.1f) % 1f
                abs(nx - trainX) < 0.14f && ny > 0.4f && ny < 0.8f || (row == rows - 2 && column % 6 == 0)
            }
            PixelAnimationKind.FLASHLIGHT_BEAM -> {
                val reach = (phaseNow * 0.12f) % 1f
                ny < 0.8f && ny > 0.12f && abs(nx - 0.5f) < (0.08f + (0.8f - ny) * 0.3f * reach)
            }
            PixelAnimationKind.CASSETTE_EJECT -> {
                val slide = (phaseNow * 0.12f) % 1f
                abs(nx - slide) < 0.2f && ny in 0.25f..0.75f && ((row + column) % 3 != 0)
            }
            PixelAnimationKind.GRAVITY_SAND -> {
                val tiltBias = tilt * 0.12f
                val pile = ny > 0.62f + (nx - 0.5f) * tiltBias * 4f
                pile && (column * 11 + row * 7 + (phaseNow * 2f).toInt()) % 4 != 0
            }
            PixelAnimationKind.POWER_DIMMING -> {
                val fade = (phaseNow * 0.1f) % 1f
                val distance = minOf(nx, 1f - nx, ny, 1f - ny)
                distance > fade * 0.48f && (row + column) % 2 == 0
            }
            PixelAnimationKind.HOTSPOT_BEACON -> {
                val dx = nx - 0.5f; val dy = ny - 0.78f
                val radius = kotlin.math.sqrt(dx * dx + dy * dy)
                val ring = (phaseNow * 0.11f) % 0.65f
                abs(radius - ring) < 0.06f && dy < 0f || abs(dx) < 0.04f && ny > 0.67f
            }
            PixelAnimationKind.CLIPBOARD_MAGNET -> {
                abs(nx - 0.5f) < 0.32f && ny > 0.3f && ny < 0.7f && (row == rows / 3 || row == rows * 2 / 3 || column == columns / 3 || column == columns * 2 / 3)
            }
            PixelAnimationKind.DND_MOON -> {
                val dx = nx - 0.43f; val dy = ny - 0.5f
                val outer = dx * dx + dy * dy < 0.13f
                val innerX = nx - 0.52f
                outer && innerX * innerX + dy * dy > 0.08f || (column * 7 + row * 11) % 31 == 0
            }
            PixelAnimationKind.AIRPLANE_TAKEOFF -> {
                val x = (phaseNow * 0.12f) % 1f
                abs(nx - x) < 0.16f && abs(ny - (0.7f - x * 0.35f)) < 0.1f
            }
            PixelAnimationKind.USB_TEETH -> {
                abs(nx - 0.5f) < 0.12f && ny > 0.25f && ny < 0.75f && row % 2 == 0 ||
                    abs(ny - 0.5f) < 0.12f && abs(nx - 0.5f) < 0.3f && column % 3 == 0
            }
            PixelAnimationKind.CPU_HEATMAP -> {
                val heat = ((column * 17 + row * 13 + (phaseNow * 2f).toInt()) % 7) / 7f
                nx in 0.2f..0.8f && ny in 0.25f..0.75f && heat < (0.25f + amplitude * 0.75f)
            }
            PixelAnimationKind.RAM_DEFRAG -> {
                val block = (column * 3 + (phaseNow * 2f).toInt()) % 7
                ny > 0.62f && (block < 5 || (column + row) % 5 == 0)
            }
            PixelAnimationKind.BUBBLE_LEVEL -> {
                val bubble = 0.5f + tilt * 0.36f
                abs(nx - bubble) < 0.12f && abs(ny - 0.5f) < 0.17f || abs(ny - 0.5f) < 0.04f && column % 3 == 0
            }
            PixelAnimationKind.ROTATE_CUBE -> {
                val x = abs(nx - 0.5f); val y = abs(ny - 0.5f)
                (abs(x - y) < 0.055f || abs(x + y - 0.42f) < 0.055f) && abs(sin(phaseNow)) > 0.1f
            }
            PixelAnimationKind.NFC_RIPPLE -> {
                val dx = nx - 0.5f; val dy = ny - 0.5f
                abs(abs(dx) + abs(dy) - (phaseNow * 0.12f % 0.7f)) < 0.06f
            }
            PixelAnimationKind.BIOMETRIC_SCAN -> {
                val ridge = abs(sin(nx * 45f + sin(ny * 12f) * 3f)) < 0.25f
                ridge && abs(ny - (phaseNow % (2f * Math.PI.toFloat()) / (2f * Math.PI.toFloat()))) < 0.18f
            }
            PixelAnimationKind.ZIPPER -> {
                val opened = (phaseNow * 0.12f) % 1f
                abs(ny - 0.5f) < 0.08f && abs(nx - 0.5f) > opened * 0.5f && column % 2 == 0
            }
            PixelAnimationKind.BARN_DOOR -> {
                val open = (phaseNow * 0.12f) % 0.5f
                (nx < 0.5f - open || nx > 0.5f + open) && ny > 0.25f && ny < 0.75f && (column % 3 == 0)
            }
            PixelAnimationKind.MITOSIS -> {
                val split = abs(sin(phaseNow * 0.7f)) * 0.22f
                val dx = minOf(abs(nx - (0.5f - split)), abs(nx - (0.5f + split)))
                dx * dx + (ny - 0.5f) * (ny - 0.5f) < 0.1f
            }
            PixelAnimationKind.SPRING_COIL -> {
                val x = (nx - 0.5f) * 8f
                abs(ny - (0.5f + 0.2f * sin(x * 3f + phaseNow))) < 0.08f
            }
            PixelAnimationKind.MAGNET_FUSION -> {
                val separation = 0.18f + 0.18f * abs(sin(phaseNow * 0.5f))
                abs(nx - (0.5f - separation)) < 0.09f && ny in 0.35f..0.65f ||
                    abs(nx - (0.5f + separation)) < 0.09f && ny in 0.35f..0.65f
            }
            PixelAnimationKind.MOSAIC_AMBIENT -> {
                val tile = (column / 3 + row / 2 + (phaseNow * 0.35f).toInt()) % 4
                tile == 0 && (column + row) % 2 == 0
            }
            PixelAnimationKind.DUAL_PORTAL -> {
                val left = kotlin.math.sqrt((nx - 0.18f) * (nx - 0.18f) + (ny - 0.5f) * (ny - 0.5f))
                val right = kotlin.math.sqrt((nx - 0.82f) * (nx - 0.82f) + (ny - 0.5f) * (ny - 0.5f))
                abs(left - (0.16f + 0.03f * sin(phaseNow))) < 0.07f || abs(right - (0.16f - 0.03f * sin(phaseNow))) < 0.07f
            }
            PixelAnimationKind.PAC_MAZE -> {
                val path = (column + (phaseNow * 1.5f).toInt()) % 7
                (row == rows / 2 && column % 4 != 0) || (column == columns / 2 && row % 3 == path % 3)
            }
            PixelAnimationKind.SATELLITE_ORBIT -> {
                val angle = phaseNow * 0.6f + nx * 1.2f
                abs(ny - (0.5f + 0.32f * sin(angle))) < 0.08f && (column + row) % 3 == 0
            }
            PixelAnimationKind.LIGHTHOUSE -> {
                val sweep = (phaseNow * 0.11f) % 1f
                abs(nx - sweep) < 0.1f && ny < 0.58f && ny > 0.35f
            }
            PixelAnimationKind.TRAFFIC_LIGHT -> {
                val active = (phaseNow.toInt() % 3)
                val lamp = if (ny < 0.38f) 0 else if (ny < 0.65f) 1 else 2
                abs(nx - 0.5f) < 0.13f && abs(ny - (0.25f + lamp * 0.25f)) < 0.12f && lamp == active
            }
            PixelAnimationKind.PIXEL_TAFFY -> {
                val waist = 0.08f + 0.25f * abs(sin(phaseNow * 0.7f))
                abs(nx - 0.5f) < waist + abs(ny - 0.5f) * 0.48f && ny in 0.2f..0.8f
            }
            PixelAnimationKind.HEART_SHIELD_BAR -> {
                val slot = (nx * 8f).toInt()
                slot < (progress * 8f).toInt() && ny in 0.32f..0.68f && (row + column) % 3 != 0
            }
            PixelAnimationKind.ENVELOPE_TICKER -> {
                val scroll = ((column + (phaseNow * 2f).toInt()) % 7)
                abs(ny - 0.5f) < 0.2f && (scroll == 1 || scroll == 5 || row == rows / 2)
            }
            PixelAnimationKind.BATTERY_WINGS -> {
                abs(ny - (0.5f - abs(nx - 0.5f) * 0.8f)) < 0.1f && (column + row) % 2 == 0
            }
            PixelAnimationKind.WIND_TURBINE_BLADES -> {
                val dx = nx - 0.5f; val dy = ny - 0.5f
                val angle = kotlin.math.atan2(dy, dx) + phaseNow
                kotlin.math.sqrt(dx * dx + dy * dy) < 0.42f && abs(sin(angle * 2f)) < 0.13f
            }
            PixelAnimationKind.WATERFALL_SPECTRUM -> {
                val amp = 0.25f + amplitude * 0.65f * (0.5f + 0.5f * sin(nx * 15f + phaseNow))
                ny > 1f - amp && (column + row * 2) % 3 != 0
            }
            PixelAnimationKind.KALEIDOSCOPE -> {
                val dx = abs(nx - 0.5f); val dy = abs(ny - 0.5f)
                val pattern = abs(sin((dx + dy) * 26f + phaseNow))
                pattern < 0.2f && (row + column) % 2 == 0
            }
            PixelAnimationKind.VU_METER -> {
                val radius = kotlin.math.sqrt((nx - 0.5f) * (nx - 0.5f) + (ny - 0.8f) * (ny - 0.8f))
                radius in 0.25f..0.47f && ny < 0.82f && abs(sin(kotlin.math.atan2(ny - 0.8f, nx - 0.5f) * 2f + phaseNow)) < 0.2f
            }
            PixelAnimationKind.FIREWORKS_CONFETTI -> {
                val seed = (column * 13 + row * 23) % 31
                val age = (phaseNow * 0.15f + seed * 0.033f) % 1f
                abs(nx - (0.5f + 0.35f * sin(seed.toFloat()))) < 0.08f && abs(ny - (0.45f + age * age * 0.5f)) < 0.08f
            }
            PixelAnimationKind.CHARGING_ARC -> {
                val arc = abs(sin(nx * 31f + phaseNow * 3f))
                arc < 0.22f && ny > 0.25f && ny < 0.78f && ((column + row) % 3 != 0)
            }
            PixelAnimationKind.MAGMA_COOL -> {
                val cool = progress
                val crack = abs(sin(nx * 23f + ny * 17f + phaseNow * 0.2f))
                ny > 0.2f && crack < 0.18f + cool * 0.22f
            }
            PixelAnimationKind.DIGITAL_PUDDLE -> {
                val level = (phaseNow * 0.08f) % 0.7f
                ny > 0.75f - level + 0.04f * sin(nx * 12f + phaseNow) && (column * 3 + row) % 4 != 0
            }
            PixelAnimationKind.SOLAR_PANEL -> {
                val shimmer = (nx * 0.7f + ny * 0.4f + phaseNow * 0.06f) % 0.4f
                (column % 3 != 0 && row % 2 == 0) || shimmer < 0.05f
            }
            PixelAnimationKind.PARACHUTE_DROP -> {
                val fall = (phaseNow * 0.1f) % 1f
                abs(nx - 0.5f) < (0.08f + fall * 0.06f) && abs(ny - fall) < 0.11f ||
                    abs(ny - (fall - 0.12f)) < 0.06f && abs(nx - 0.5f) < 0.3f
            }
            PixelAnimationKind.FOOTSTEPS -> {
                val side = (column / 4) % 2
                val stepPhase = (phaseNow * 1.2f + side * Math.PI.toFloat()) % (2f * Math.PI.toFloat())
                abs(ny - (0.72f - 0.25f * abs(sin(stepPhase)))) < 0.1f && column % 4 < 2
            }
            PixelAnimationKind.ODOMETER -> {
                val digit = (phaseNow.toInt() + column / 4) % 10
                ny > 0.2f && ny < 0.8f && (row + digit) % 4 == 0
            }
            PixelAnimationKind.CHECKERED_FLAG -> {
                val wave = 0.5f + 0.1f * sin(nx * 12f + phaseNow)
                ny > wave && (row + column) % 2 == 0
            }
            PixelAnimationKind.PORTAL_GATE -> {
                val dx = nx - (0.5f + 0.04f * sin(phaseNow)); val dy = ny - 0.5f
                val radius = kotlin.math.sqrt(dx * dx + dy * dy)
                abs(radius - 0.28f) < 0.08f && abs(sin(kotlin.math.atan2(dy, dx) * 4f + phaseNow)) > 0.25f
            }
            PixelAnimationKind.WIFI_TOWER -> {
                val dx = nx - 0.5f; val dy = ny - 0.85f
                val r = kotlin.math.sqrt(dx * dx + dy * dy)
                abs(r - (0.15f + (phaseNow * 0.1f % 0.5f))) < 0.055f && dy < 0f
            }
            PixelAnimationKind.CELLULAR_BARS -> {
                val bars = ((column * 5) % 13) / 13f
                nx < 0.25f + progress * 0.65f && ny > 1f - bars && column % 3 == 0
            }
            PixelAnimationKind.FIREWALL_WALL -> {
                ny > 1f - progress && (row % 2 == 0 || column % 3 == 0)
            }
            PixelAnimationKind.SCREENSHOT_SHUTTER -> {
                val dx = abs(nx - 0.5f); val dy = abs(ny - 0.5f)
                abs(dx - dy) < 0.09f || (dx < 0.06f && dy < 0.06f && abs(sin(phaseNow)) > 0.5f)
            }
            PixelAnimationKind.SUN_DIAL -> {
                val dx = nx - 0.5f; val dy = ny - 0.5f
                val radius = kotlin.math.sqrt(dx * dx + dy * dy)
                abs(radius - 0.18f) < 0.08f || (abs(sin(kotlin.math.atan2(dy, dx) * 8f + phaseNow)) < 0.18f && radius < 0.46f)
            }
            PixelAnimationKind.VOLUME_STAIRCASE -> {
                val level = (progress * columns).toInt()
                column < level && ny > 1f - (column.toFloat() / columns) && (column + row) % 3 != 0
            }
            PixelAnimationKind.PROXIMITY_CURTAIN -> {
                val inset = (phaseNow * 0.1f) % 0.38f
                (nx < inset || nx > 1f - inset) && (row + column) % 2 == 0
            }
            PixelAnimationKind.CURTAIN_PART -> {
                val gap = (phaseNow * 0.1f) % 0.5f
                (nx < 0.5f - gap || nx > 0.5f + gap) && (column % 2 == 0)
            }
            PixelAnimationKind.IRIS_APERTURE -> {
                val radius = kotlin.math.sqrt((nx - 0.5f) * (nx - 0.5f) + (ny - 0.5f) * (ny - 0.5f))
                radius < (phaseNow * 0.09f) % 0.55f && abs(sin(kotlin.math.atan2(ny - 0.5f, nx - 0.5f) * 6f)) > 0.25f
            }
            PixelAnimationKind.TETRIS_LINE_CLEAR -> {
                row == rows - 2 && abs(sin(phaseNow * 4f)) > 0.35f || ny > 0.72f && (row + column) % 3 != 0
            }
            PixelAnimationKind.ACCORDION -> {
                val pleat = 0.5f + 0.38f * sin(nx * 22f + phaseNow)
                abs(ny - pleat) < 0.09f || column % 5 == 0
            }
            PixelAnimationKind.VERTICAL_SLATS -> {
                val open = abs(sin(phaseNow * 0.6f))
                column % 4 == 0 && (ny < 0.5f - open * 0.25f || ny > 0.5f + open * 0.25f)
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
