package com.notchly.dynamicisland.overlay.glass

import android.graphics.RuntimeShader
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.drawscope.DrawScope

/** Lensa tepi (AGSL, Android 13+): kilap searah cahaya, kaustik bergerak, dan sedikit pinggiran warna. */
private const val AGSL = """
uniform float2 size;
uniform float2 origin;
uniform float2 radii;
uniform float phase;
uniform float refraction;
uniform float gloss;
uniform float3 tint;

float shape(float2 p) {
    float r = p.y < 0.0 ? radii.x : radii.y;
    float2 q = abs(p) - (size * 0.5 - float2(r));
    return length(max(q, float2(0.0))) + min(max(q.x, q.y), 0.0) - r;
}

half4 main(float2 xy) {
    float2 p = xy - origin - size * 0.5;
    float d = shape(p);
    if (d > 0.0) return half4(0.0);
    float band = clamp(max(radii.x, radii.y) * 0.7, 8.0, 48.0);
    float t = clamp(1.0 + d / band, 0.0, 1.0);
    float lens = t * t * t;
    float2 g = float2(shape(p + float2(1.0, 0.0)) - shape(p - float2(1.0, 0.0)),
                      shape(p + float2(0.0, 1.0)) - shape(p - float2(0.0, 1.0)));
    float2 n = g / max(length(g), 0.001);
    float a = dot(n, float2(-0.55, -0.835));
    float spec = pow(max(a, 0.0), 6.0) * lens + pow(max(-a, 0.0), 10.0) * lens * 0.6;
    float wave = 0.5 + 0.5 * sin((p.x / size.x) * 6.0 + (p.y / size.y) * 3.0 + phase * 6.2831853 + lens * 5.0);
    float caustic = lens * wave * refraction * 0.34;
    float3 fringe = float3(0.5 + 0.5 * sin(t * 9.0), 0.5 + 0.5 * sin(t * 9.0 + 2.1),
                           0.5 + 0.5 * sin(t * 9.0 + 4.2)) * lens * refraction * 0.16;
    float alpha = clamp(spec * gloss * 0.9 + caustic * 0.6 + lens * refraction * 0.08, 0.0, 0.85);
    float3 color = min(float3(spec * gloss) + tint * caustic + fringe, float3(alpha));
    return half4(half3(color), half(alpha));
}
"""

/** Null di bawah Android 13 atau bila GPU menolak shader; lapisan Canvas tetap menggambar kacanya. */
internal class GlassShader private constructor(private val shader: Any, private val brush: ShaderBrush) {
    fun draw(scope: DrawScope, rect: Rect, top: Float, bottom: Float, phase: Float, material: GlassMaterial) {
        if (Build.VERSION.SDK_INT >= 33) update(shader as RuntimeShader, rect, top, bottom, phase, material)
        scope.drawRect(brush, Offset(rect.left, rect.top), rect.size)
    }

    @RequiresApi(33)
    private fun update(s: RuntimeShader, rect: Rect, top: Float, bottom: Float, phase: Float, m: GlassMaterial) {
        s.setFloatUniform("size", rect.width, rect.height)
        s.setFloatUniform("origin", rect.left, rect.top)
        s.setFloatUniform("radii", top, bottom)
        s.setFloatUniform("phase", phase)
        s.setFloatUniform("refraction", m.refraction)
        s.setFloatUniform("gloss", m.gloss)
        s.setFloatUniform("tint", m.tint.red, m.tint.green, m.tint.blue)
    }

    companion object {
        fun create(): GlassShader? {
            if (Build.VERSION.SDK_INT < 33) return null
            return runCatching {
                val shader = RuntimeShader(AGSL)
                GlassShader(shader, ShaderBrush(shader))
            }.getOrNull()
        }
    }
}
