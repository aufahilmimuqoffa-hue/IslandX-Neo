package com.notchly.dynamicisland.overlay

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.platform.LocalContext
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.notchly.dynamicisland.core.Config
import com.notchly.dynamicisland.core.EqStyle
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin

private val RAINBOW = listOf(
    Color(0xFFFF4D8D), Color(0xFFFF7A45), Color(0xFFFFC53D), Color(0xFF7EE787),
    Color(0xFF35E0C2), Color(0xFF4DA3FF), Color(0xFFB18CFF),
)

/**
 * Equalizer saat media diputar. Bawaannya animasi hiasan; bila "ikuti ketukan" aktif dan diizinkan,
 * tingginya mengikuti suara yang sedang diputar lewat [BeatMeter].
 */
@Composable
fun Equalizer(config: Config, playing: Boolean, color: Color, height: Dp, tinted: Boolean = false) {
    val bars = config.eqBars.coerceIn(3, 9)
    val spin = if (playing) {
        rememberInfiniteTransition(label = "eq").animateFloat(
            0f, (2 * PI).toFloat(),
            infiniteRepeatable(tween(240_000 / config.eqSpeed.coerceIn(50, 200), easing = LinearEasing)),
            label = "phase",
        )
    } else null
    val context = LocalContext.current
    val listen = config.beatSync && playing
    DisposableEffect(listen) {
        if (listen) BeatMeter.start(context.applicationContext)
        onDispose { if (listen) BeatMeter.stop() }
    }
    val width = if (config.eqStyle == EqStyle.RING) height else (bars * (config.eqBarWidth + 2) - 2).dp

    Canvas(Modifier.width(width).height(height).graphicsLayer()) {
        // Fase dibaca di sini agar hanya gambarnya yang diperbarui tiap frame.
        val phase = spin?.value ?: 0f
        // Kelipatan bulat dari fase membuat pengulangan tanpa sambungan.
        val live = if (listen) BeatMeter.levels.value else null
        val loud = live?.let { it.average().toFloat() * 1.6f }?.coerceIn(0.08f, 1f) ?: 1f
        fun level(i: Int, at: Float = phase) = if (!playing) 0.2f
        else if (live != null) 0.15f + 0.85f * live[i * BeatMeter.BANDS / bars]
        else 0.2f + 0.8f * abs(sin(at * (2 + i * 3 % 5) + i * 1.3f) * 0.7f + sin(at * (3 + i % 3) + i) * 0.3f)

        // Warna sampul lagu mengalahkan pelangi; tiap batang sedikit berbeda terangnya.
        fun paint(i: Int) = if (tinted) lerp(color, Color.White, i % 3 * 0.17f)
        else if (config.eqRainbow) RAINBOW[i * RAINBOW.size / bars % RAINBOW.size] else color
        val slot = size.width / bars
        val bar = slot * config.eqBarWidth / (config.eqBarWidth + 2f)
        val round = CornerRadius(bar / 2)
        when (config.eqStyle) {
            EqStyle.BARS, EqStyle.MIRROR -> repeat(bars) { i ->
                // Puncak melayang: tinggi tertinggi sesaat sebelumnya, digambar sebagai garis terpisah.
                val cap = 2.dp.toPx()
                val room = if (config.eqPeaks) size.height - cap * 2 else size.height
                val h = (room * level(i)).coerceAtLeast(bar)
                if (config.eqPeaks) {
                    val peak = maxOf(level(i), level(i, phase - 0.12f), level(i, phase - 0.24f))
                    val y = if (config.eqStyle == EqStyle.BARS) size.height - (room * peak).coerceAtLeast(bar) - cap * 2
                    else (size.height - (room * peak).coerceAtLeast(bar)) / 2 - cap
                    drawRoundRect(paint(i), Offset(i * slot + (slot - bar) / 2, y.coerceAtLeast(0f)), Size(bar, cap), round)
                }
                val top = if (config.eqStyle == EqStyle.BARS) size.height - h else (size.height - h) / 2
                if (config.neon) {
                    val halo = bar * 0.45f
                    drawRoundRect(paint(i).copy(alpha = 0.3f), Offset(i * slot + (slot - bar) / 2 - halo, top - halo),
                        Size(bar + halo * 2, h + halo * 2), CornerRadius(bar / 2 + halo))
                }
                drawRoundRect(paint(i), Offset(i * slot + (slot - bar) / 2, top), Size(bar, h), round)
            }
            EqStyle.DOTS -> repeat(bars) { i ->
                val r = bar / 2
                drawCircle(paint(i), r, Offset(i * slot + slot / 2, size.height - r - (size.height - bar) * level(i)))
            }
            EqStyle.WAVE -> {
                fun wave(shift: Float, amount: Float, tone: Color) {
                    val path = Path()
                    for (step in 0..32) {
                        val x = size.width * step / 32
                        // Amplitudo mengecil di kedua ujung.
                        val envelope = sin(PI.toFloat() * step / 32)
                        val swing = if (playing) sin(step / 32f * bars * 1.6f + phase * 3 + shift) else 0f
                        val y = size.height / 2 + size.height / 2 * amount * loud * envelope * swing
                        if (step == 0) path.moveTo(x, y) else path.lineTo(x, y)
                    }
                    drawPath(path, tone, style = Stroke(2.dp.toPx(), cap = StrokeCap.Round))
                }
                wave(2f, 0.55f, paint(bars - 1).copy(alpha = 0.55f))
                wave(0f, 0.9f, paint(0))
            }
            EqStyle.RING -> {
                val outer = size.minDimension / 2
                repeat(3) { i ->
                    val t = if (playing) (phase / (2 * PI).toFloat() * 2 + i / 3f) % 1f else (i + 1) / 3f
                    drawCircle(
                        paint(i).copy(alpha = 1f - t * 0.8f), outer * (0.25f + 0.7f * t),
                        style = Stroke(2.dp.toPx()),
                    )
                }
                drawCircle(color, outer * 0.22f * (0.8f + 0.4f * level(1)))
            }
        }
    }
}
