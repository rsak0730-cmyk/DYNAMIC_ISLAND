package com.ios27.island.ui.island

import android.graphics.BlurMaskFilter
import android.graphics.Paint as NativePaint
import android.graphics.RectF
import android.graphics.RuntimeShader
import android.os.Build
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** AGSL aura whose signed-distance boundary shares the pill's animated dimensions and corner radius. */
object IslandSdfGlowShader {
    private const val SOURCE = """
        uniform float2 uResolution;
        uniform float2 uPillSize;
        uniform float uCornerRadius;
        uniform float uGlowSpread;
        uniform float uGlowIntensity;
        uniform float uTime;
        uniform color uPrimaryColor;
        uniform color uSecondaryColor;
        float sdRoundBox(float2 p, float2 b, float r) {
            float2 q = abs(p) - b + r;
            return length(max(q, 0.0)) + min(max(q.x, q.y), 0.0) - r;
        }
        half4 main(float2 fragCoord) {
            float2 center = uResolution * 0.5;
            float2 p = fragCoord - center;
            float2 halfSize = uPillSize * 0.5;
            float dist = sdRoundBox(p, halfSize, uCornerRadius);
            float outsideMask = smoothstep(-1.0, 1.5, dist);
            float falloff = exp(-max(dist, 0.0) / max(uGlowSpread, 1.0)) * outsideMask;
            float angle = atan(p.y, p.x) + uTime * 0.8;
            float blend = 0.5 + 0.5 * sin(angle);
            color glowColor = mix(uPrimaryColor, uSecondaryColor, blend);
            float alpha = clamp(falloff * uGlowIntensity, 0.0, 1.0);
            return half4(glowColor.r * alpha, glowColor.g * alpha, glowColor.b * alpha, alpha);
        }
    """
    fun create(): RuntimeShader? = if (Build.VERSION.SDK_INT >= 33) runCatching { RuntimeShader(SOURCE) }.getOrNull() else null
}

fun Modifier.curvedIslandGlow(
    shader: RuntimeShader?,
    width: Dp,
    height: Dp,
    cornerRadius: Dp,
    primary: Color,
    secondary: Color,
    intensity: Float,
    timeSeconds: Float
): Modifier = drawBehind {
    val pillWidth = width.toPx().coerceAtMost(size.width)
    val pillHeight = height.toPx().coerceAtMost(size.height)
    val left = (size.width - pillWidth) * 0.5f
    val top = (size.height - pillHeight) * 0.5f
    val radius = cornerRadius.toPx().coerceAtMost(minOf(pillWidth, pillHeight) * 0.5f)
    val boundedIntensity = intensity.coerceIn(0f, 0.72f)
    val shaderDrawn = if (shader != null && Build.VERSION.SDK_INT >= 33) {
        runCatching {
            shader.setFloatUniform("uResolution", size.width, size.height)
            shader.setFloatUniform("uPillSize", pillWidth, pillHeight)
            shader.setFloatUniform("uCornerRadius", radius)
            shader.setFloatUniform("uGlowSpread", 18.dp.toPx())
            shader.setFloatUniform("uGlowIntensity", boundedIntensity)
            shader.setFloatUniform("uTime", timeSeconds)
            shader.setColorUniform("uPrimaryColor", primary.toArgbCompat())
            shader.setColorUniform("uSecondaryColor", secondary.toArgbCompat())
            val paint = NativePaint(NativePaint.ANTI_ALIAS_FLAG).apply { this.shader = shader }
            drawIntoCanvas { canvas -> canvas.nativeCanvas.drawRect(0f, 0f, size.width, size.height, paint) }
        }.isSuccess
    } else false
    // A second, softer native mask-filter aura softens the SDF edge (and is the complete fallback below API 33).
    val bounds = RectF(left, top, left + pillWidth, top + pillHeight)
    val blurPaint = NativePaint(NativePaint.ANTI_ALIAS_FLAG).apply {
        color = primary.toArgbCompat()
        style = NativePaint.Style.STROKE
        strokeWidth = 5.dp.toPx()
        alpha = (boundedIntensity * (if (shaderDrawn) 0.28f else 0.72f) * 255f).toInt().coerceIn(0, 255)
        maskFilter = BlurMaskFilter(18.dp.toPx(), BlurMaskFilter.Blur.NORMAL)
    }
    drawIntoCanvas { canvas -> canvas.nativeCanvas.drawRoundRect(bounds, radius, radius, blurPaint) }
    blurPaint.maskFilter = null
}

private fun Color.toArgbCompat(): Int = android.graphics.Color.argb(
    (alpha * 255f).toInt(), (red * 255f).toInt(), (green * 255f).toInt(), (blue * 255f).toInt()
)
