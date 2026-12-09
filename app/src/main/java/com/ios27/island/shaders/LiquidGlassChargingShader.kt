package com.ios27.island.shaders

import android.graphics.RuntimeShader
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RenderEffect
import androidx.compose.ui.graphics.asComposeRenderEffect

/** API 33+ AGSL rim shader. The caller supplies the pill content as the `content` shader input. */
@RequiresApi(Build.VERSION_CODES.TIRAMISU)
class LiquidGlassChargingShader {
    private val runtime = RuntimeShader(SOURCE)

    val renderEffect: RenderEffect
        get() = android.graphics.RenderEffect
            .createRuntimeShaderEffect(runtime, "content")
            .asComposeRenderEffect()

    fun update(width: Float, height: Float, time: Float, watts: Float, temperatureC: Float, tilt: Float, tint: Color) {
        runtime.setFloatUniform("uSize", width.coerceAtLeast(1f), height.coerceAtLeast(1f))
        runtime.setFloatUniform("uTime", time)
        runtime.setFloatUniform("uWatts", watts.coerceAtLeast(0f))
        runtime.setFloatUniform("uTemp", temperatureC)
        runtime.setFloatUniform("uTilt", tilt)
        runtime.setFloatUniform("uTint", tint.red, tint.green, tint.blue, tint.alpha)
    }

    private companion object {
        const val SOURCE = """
            uniform shader content;
            uniform float2 uSize;
            uniform float uTime;
            uniform float uWatts;
            uniform float uTemp;
            uniform float uTilt;
            uniform float4 uTint;

            half4 main(float2 p) {
                half4 base = content.eval(p);
                float edge = min(min(p.x, uSize.x - p.x), min(p.y, uSize.y - p.y));
                float edgeGlow = exp(-max(edge, 0.0) * 0.12);
                float fastCharge = clamp((uWatts - 9.0) / 9.0, 0.0, 1.0);
                float hot = clamp((uTemp - 37.0) / 5.0, 0.0, 1.0);
                float pulse = 0.72 + 0.28 * sin(uTime * 2.4 + p.x * 0.018 + uTilt);
                float glow = edgeGlow * pulse * (0.10 + 0.16 * fastCharge + 0.30 * hot);
                half3 tint = half3(uTint.r, uTint.g, uTint.b);
                half3 rgb = mix(base.rgb, tint, half(clamp(glow, 0.0, 0.42)));
                return half4(rgb, base.a);
            }
        """
    }
}
