package com.ios27.island.pixel

import android.graphics.RuntimeShader
import androidx.annotation.RequiresApi

/** AGSL fragments use an input shader supplied by RenderEffect.createRuntimeShaderEffect. */
@RequiresApi(33)
object PixelAgslShaders {
    private const val INPUT = "uniform shader content; uniform float2 resolution;"

    private const val VOXEL = """
        uniform shader content;
        uniform float uPixelSize;
        half4 main(float2 p) {
          float cell = max(uPixelSize, 1.0);
          float2 q = floor(p / cell) * cell + cell * 0.5;
          return content.eval(q);
        }
    """

    private const val DITHER = """
        uniform shader content;
        uniform float uProgress;
        float bayer(float2 p) {
          float x = mod(floor(p.x), 4.0);
          float y = mod(floor(p.y), 4.0);
          if (y < 1.0) { if (x < 1.0) return 0.0/16.0; if (x < 2.0) return 8.0/16.0; if (x < 3.0) return 2.0/16.0; return 10.0/16.0; }
          if (y < 2.0) { if (x < 1.0) return 12.0/16.0; if (x < 2.0) return 4.0/16.0; if (x < 3.0) return 14.0/16.0; return 6.0/16.0; }
          if (y < 3.0) { if (x < 1.0) return 3.0/16.0; if (x < 2.0) return 11.0/16.0; if (x < 3.0) return 1.0/16.0; return 9.0/16.0; }
          if (x < 1.0) return 15.0/16.0; if (x < 2.0) return 7.0/16.0; if (x < 3.0) return 13.0/16.0; return 5.0/16.0;
        }
        half4 main(float2 p) {
          if (bayer(p) > uProgress) return half4(0.0);
          return content.eval(p);
        }
    """

    private const val CRT = """
        uniform shader content;
        uniform float2 resolution;
        uniform float uProgress;
        half4 main(float2 p) {
          float t = clamp(uProgress, 0.0, 1.0);
          float v = mix(1.0, 2.0 / max(resolution.y, 1.0), smoothstep(0.0, 0.62, t));
          float h = mix(1.0, 2.0 / max(resolution.x, 1.0), smoothstep(0.42, 1.0, t));
          float2 q = p;
          q.y = (p.y - resolution.y * 0.5) / v + resolution.y * 0.5;
          q.x = (p.x - resolution.x * 0.5) / h + resolution.x * 0.5;
          if (q.y < 0.0 || q.y > resolution.y || q.x < 0.0 || q.x > resolution.x) return half4(0.0);
          return content.eval(q);
        }
    """

    private const val RGB_GLITCH = """
        uniform shader content;
        uniform float uShift;
        half4 main(float2 p) {
          float2 d = float2(clamp(uShift, -8.0, 8.0), 0.0);
          half4 center = content.eval(p);
          half4 left = content.eval(p - d);
          half4 right = content.eval(p + d);
          return half4(right.r, center.g, left.b, center.a);
        }
    """

    fun voxel(pixelSize: Float): RuntimeShader = RuntimeShader(VOXEL).apply {
        setFloatUniform("uPixelSize", pixelSize.coerceIn(1f, 24f))
    }

    fun dither(progress: Float): RuntimeShader = RuntimeShader(DITHER).apply {
        setFloatUniform("uProgress", progress.coerceIn(0f, 1f))
    }

    fun crtCollapse(progress: Float, width: Float, height: Float): RuntimeShader = RuntimeShader(CRT).apply {
        setFloatUniform("uProgress", progress.coerceIn(0f, 1f))
        setFloatUniform("resolution", width.coerceAtLeast(1f), height.coerceAtLeast(1f))
    }

    fun rgbGlitch(shiftPx: Float): RuntimeShader = RuntimeShader(RGB_GLITCH).apply {
        setFloatUniform("uShift", shiftPx.coerceIn(-8f, 8f))
    }
}
