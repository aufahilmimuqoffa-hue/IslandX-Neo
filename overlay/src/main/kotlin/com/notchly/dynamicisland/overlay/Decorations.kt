package com.notchly.dynamicisland.overlay

import androidx.compose.animation.core.withInfiniteAnimationFrameMillis
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import com.notchly.dynamicisland.core.MusicDecor
import kotlin.math.sin

/** Angka acak tetap 0..1 untuk partikel ke-[i]. */
private fun seed(i: Int, salt: Int) = (((i * 73 + salt * 151 + 17) * 2654435761L) ushr 7 and 1023L) / 1023f

/** Hiasan yang bergerak di belakang isi kartu musik; diam saat lagu dijeda. */
@Composable
internal fun MusicDecoration(kind: MusicDecor, accent: Color, moving: Boolean, modifier: Modifier) {
    var time by remember { mutableLongStateOf(4_200L) }
    LaunchedEffect(moving) {
        if (!moving) return@LaunchedEffect
        var last = 0L
        while (true) withInfiniteAnimationFrameMillis {
            if (last != 0L) time += it - last
            last = it
        }
    }
    Canvas(modifier.graphicsLayer()) {
        val t = time / 1000f
        when (kind) {
            MusicDecor.NONE -> Unit
            MusicDecor.STARS -> stars(t, accent)
            MusicDecor.RAIN -> repeat(34) { i ->
                val p = (seed(i, 1) + t * (0.7f + seed(i, 2) * 0.6f)) % 1f
                val x = seed(i, 3) * size.width
                val y = p * (size.height + 24.dp.toPx()) - 20.dp.toPx()
                drawLine(accent.copy(alpha = 0.18f + seed(i, 4) * 0.22f), Offset(x, y),
                    Offset(x - 3.dp.toPx(), y + 13.dp.toPx()), 1.3.dp.toPx(), StrokeCap.Round)
            }
            MusicDecor.SNOW -> repeat(30) { i ->
                val p = (seed(i, 1) + t * (0.08f + seed(i, 2) * 0.1f)) % 1f
                val x = seed(i, 3) * size.width + sin(t + i) * 8.dp.toPx()
                drawCircle(Color.White.copy(alpha = 0.2f + seed(i, 4) * 0.35f), (1f + seed(i, 5) * 2f).dp.toPx(),
                    Offset(x, p * size.height))
            }
            MusicDecor.BUBBLES -> repeat(16) { i ->
                val p = (seed(i, 1) + t * (0.1f + seed(i, 2) * 0.12f)) % 1f
                val r = (3f + seed(i, 5) * 9f).dp.toPx()
                val x = seed(i, 3) * size.width + sin(t * 1.4f + i) * 6.dp.toPx()
                drawCircle(accent.copy(alpha = 0.34f * (1f - p)), r, Offset(x, size.height * (1f - p)), style = Stroke(1.2.dp.toPx()))
            }
            MusicDecor.NOTES -> repeat(9) { i ->
                val p = (seed(i, 1) + t * (0.09f + seed(i, 2) * 0.09f)) % 1f
                val x = seed(i, 3) * size.width + sin(t * 1.7f + i) * 10.dp.toPx()
                val y = size.height * (1f - p)
                val s = (3f + seed(i, 5) * 2f).dp.toPx()
                val color = accent.copy(alpha = 0.45f * sin(p * Math.PI.toFloat()))
                drawCircle(color, s, Offset(x, y))
                drawLine(color, Offset(x + s * 0.85f, y), Offset(x + s * 0.85f, y - s * 3.4f), 1.6.dp.toPx(), StrokeCap.Round)
                drawLine(color, Offset(x + s * 0.85f, y - s * 3.4f), Offset(x + s * 2f, y - s * 2.4f), 1.6.dp.toPx(), StrokeCap.Round)
            }
        }
    }
}

/** Bintang berkelip dengan beberapa bintang jatuh melintas miring. */
private fun DrawScope.stars(t: Float, accent: Color) {
    repeat(22) { i ->
        val glow = 0.15f + 0.35f * (0.5f + 0.5f * sin(t * (1.5f + seed(i, 2) * 2f) + i))
        drawCircle(Color.White.copy(alpha = glow), (0.6f + seed(i, 3)).dp.toPx(),
            Offset(seed(i, 4) * size.width, seed(i, 5) * size.height))
    }
    repeat(4) { i ->
        val p = (seed(i, 7) + t * (0.28f + seed(i, 8) * 0.2f)) % 1.4f
        if (p <= 1f) {
            val head = Offset(seed(i, 9) * size.width * 0.8f + p * size.width * 0.5f, p * size.height)
            val tail = Offset(head.x - 30.dp.toPx(), head.y - 18.dp.toPx())
            drawLine(Brush.linearGradient(listOf(Color.Transparent, accent.copy(alpha = 0.85f)), tail, head),
                tail, head, 2.dp.toPx(), StrokeCap.Round)
            drawCircle(Color.White.copy(alpha = 0.9f), 1.6.dp.toPx(), head)
        }
    }
}
