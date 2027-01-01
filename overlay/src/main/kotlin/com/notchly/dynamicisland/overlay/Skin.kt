package com.notchly.dynamicisland.overlay

import android.os.Build
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.notchly.dynamicisland.core.BorderStyle
import com.notchly.dynamicisland.core.Config
import com.notchly.dynamicisland.core.Palette
import com.notchly.dynamicisland.core.ThemeId
import com.notchly.dynamicisland.overlay.glass.GlassMaterial
import com.notchly.dynamicisland.overlay.glass.GlassRenderer
import com.notchly.dynamicisland.overlay.glass.roundPath
import kotlin.math.PI
import kotlin.math.sin

private val RING = listOf(Color(0xFFFF4D8D), Color(0xFFFFC53D), Color(0xFF35E0C2), Color(0xFF4DA3FF), Color(0xFFB18CFF))

/** Palet efektif, termasuk warna dinamis Android 12+ untuk Material You dan gaya sistem. */
@Composable
fun skinOf(config: Config): Palette {
    val base = config.palette()
    val system = config.theme == ThemeId.SYSTEM
    val dark = !system || isSystemInDarkTheme()
    fun long(c: Color) = c.toArgb().toLong() and 0xFFFFFFFFL
    if ((config.theme != ThemeId.MATERIAL_YOU && !system) || Build.VERSION.SDK_INT < 31) {
        return if (dark) base else base.copy(background = 0xFFF2F2F2, text = 0xFF1F1F1F, icon = 0xFF0B57D0)
    }
    val context = LocalContext.current
    val scheme = if (dark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
    return base.copy(
        background = long(scheme.surfaceContainer), text = long(scheme.onSurface), icon = long(scheme.primary),
    )
}

/** Semua yang dibutuhkan untuk menggambar permukaan satu kapsul. */
data class SurfaceStyle(
    val background: Color,
    /** Bahan kaca cair; null berarti permukaan polos [background]. */
    val glass: GlassMaterial?,
    val edge: List<Color>?,
    val edgeWidth: Dp,
    val glow: Float,
    val glowPulse: Boolean,
    val shadow: Dp,
    val outline: Color,
    val light: Color?,
)

/** @param edge warna garis tepi bercahaya; null berarti mengikuti tema. */
fun surfaceStyle(
    config: Config, skin: Palette, background: Color, glass: GlassMaterial?, edge: Color? = null, light: Color? = null,
): SurfaceStyle {
    val colors = when {
        edge == null || config.borderStyle == BorderStyle.NONE -> null
        config.borderStyle == BorderStyle.RAINBOW -> RING
        config.borderStyle == BorderStyle.WHITE -> listOf(Color.White, Color.White)
        else -> listOf(edge, edge.copy(alpha = 0.55f), edge)
    }
    return SurfaceStyle(
        background, glass, colors, (config.borderWidth / 10f).dp,
        // Pada kaca, cahaya tepi dibuat jauh lebih lembut agar tidak norak.
        config.glow / 100f * if (glass != null) 0.35f else 1f, config.glowPulse,
        (if (config.shadow >= 0) config.shadow else skin.shadow).dp, Color(skin.border), light,
    )
}

/** Menggambar permukaan kapsul pada persegi mana pun tanpa komposisi ulang. */
class SurfacePainter {
    private val glass = GlassRenderer()
    private val path = Path()
    private val other = Path()

    fun DrawScope.surface(rect: Rect, top: Float, bottom: Float, style: SurfaceStyle, phase: Float) {
        if (rect.width < 2f || rect.height < 2f) return
        val dp = density
        val cap = rect.minDimension / 2
        val rt = top.coerceIn(0f, cap)
        val rb = bottom.coerceIn(0f, cap)
        val edge = style.edge
        if (edge != null && style.glow > 0f) {
            val pulse = if (style.glowPulse) 0.75f + 0.25f * sin(phase * 2 * PI * 4).toFloat() else 1f
            // Cahaya luar digambar berlapis, makin jauh makin tipis. Berjalan di semua versi Android.
            for (i in 1..6) {
                val grow = i * dp
                drawPath(
                    roundPath(other, rect.inflate(grow), rt + grow, rb + grow),
                    edge.first().copy(alpha = style.glow * pulse * 0.32f * (7 - i) / 6f), style = Stroke(dp * 1.4f),
                )
            }
        }
        val material = style.glass
        if (material != null) {
            with(glass) { glass(rect, rt, rb, material, phase) }
        } else {
            roundPath(path, rect, rt, rb)
            if (style.background.alpha >= 0.94f && style.shadow > 0.dp) {
                val spread = style.shadow.toPx() / 6f
                for (i in 1..4) {
                    val grow = i * spread
                    drawPath(
                        roundPath(other, rect.inflate(grow).translate(0f, spread), rt + grow, rb + grow),
                        Color.Black.copy(alpha = 0.04f * (5 - i)),
                    )
                }
            }
            drawPath(path, style.background)
        }
        roundPath(path, rect, rt, rb)
        style.light?.let { color ->
            // Satu periode gradien cermin, sehingga putarannya mulus.
            val span = rect.width.coerceAtLeast(1f)
            val x = rect.left + phase * span * 4
            drawPath(path, Brush.linearGradient(
                listOf(color.copy(alpha = 0f), color, Color(0x668AB4FF)),
                Offset(x, rect.top), Offset(x + span, rect.bottom), TileMode.Mirror,
            ), style = Stroke(1.5f * dp))
        }
        if (edge != null) {
            drawPath(path, Brush.sweepGradient(edge + edge.first(), rect.center), style = Stroke(style.edgeWidth.toPx()),
                alpha = if (material != null) 0.55f else 1f)
        } else if (material == null && style.outline.alpha > 0f) {
            drawPath(path, style.outline, style = Stroke(dp))
        }
    }
}

/**
 * Fase 0..1 untuk pantulan yang bergerak, dibaca hanya saat menggambar. Terus bergerak hanya bila
 * [continuous]; selain itu pantulan melintas sekali setiap [trigger] berubah lalu diam, supaya
 * ponsel tidak menggambar ulang tanpa henti.
 */
@Composable
fun rememberPhase(config: Config, still: Boolean = false, continuous: Boolean = true, trigger: Any? = Unit): State<Float> {
    val speed = config.glass.reflectSpeed
    val moving = !still && speed > 0
    if (moving && continuous) {
        return rememberInfiniteTransition(label = "reflection").animateFloat(
            0f, 1f, infiniteRepeatable(tween(900_000 / speed.coerceIn(10, 300), easing = LinearEasing)), label = "phase",
        )
    }
    val sweep = remember { Animatable(0.3f) }
    LaunchedEffect(trigger, moving) {
        if (!moving) return@LaunchedEffect
        sweep.snapTo(0.3f)
        sweep.animateTo(1.3f, tween(240_000 / speed.coerceIn(10, 300), easing = FastOutSlowInEasing))
    }
    return remember { derivedStateOf { sweep.value % 1f } }
}

/** Latar kapsul diam: bulatan, titik, dan pil kecil. */
@Composable
fun Modifier.capsule(
    skin: Palette, config: Config, glass: GlassMaterial?, edge: Color? = null, radius: Dp = 200.dp,
): Modifier {
    val style = surfaceStyle(config, skin, Color(skin.background), glass, edge)
    val painter = remember { SurfacePainter() }
    val phase = rememberPhase(config, still = glass == null, continuous = false)
    return drawBehind {
        with(painter) { surface(Rect(Offset.Zero, size), radius.toPx(), radius.toPx(), style, phase.value) }
    }.clip(RoundedCornerShape(radius))
}
