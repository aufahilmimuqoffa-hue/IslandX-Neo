package com.notchly.dynamicisland.overlay.glass

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.ImageShader
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import kotlin.math.PI
import kotlin.math.sin

/** Bintik halus untuk kaca buram, dibuat sekali. */
private val GRAIN: ShaderBrush by lazy {
    val side = 96
    val random = java.util.Random(7)
    val pixels = IntArray(side * side) {
        val v = if (random.nextBoolean()) 0xFFFFFF else 0x000000
        (random.nextInt(34) shl 24) or v
    }
    val bitmap: ImageBitmap = android.graphics.Bitmap
        .createBitmap(pixels, side, side, android.graphics.Bitmap.Config.ARGB_8888).asImageBitmap()
    ShaderBrush(ImageShader(bitmap, TileMode.Repeated, TileMode.Repeated))
}

internal fun roundPath(path: Path, rect: Rect, top: Float, bottom: Float): Path {
    path.reset()
    val t = CornerRadius(top.coerceIn(0f, rect.minDimension / 2))
    val b = CornerRadius(bottom.coerceIn(0f, rect.minDimension / 2))
    path.addRoundRect(RoundRect(rect, t, t, b, b))
    return path
}

/**
 * Menggambar satu keping kaca tebal pada [Rect] mana pun, sehingga bentuknya bebas berubah tiap frame
 * tanpa komposisi ulang. Urutan lapisan: bayangan, badan, kedalaman tepi, pantulan, lensa, lalu bibir.
 */
class GlassRenderer {
    private val shader = GlassShader.create()
    private val outline = Path()
    private val inner = Path()

    fun DrawScope.glass(rect: Rect, top: Float, bottom: Float, material: GlassMaterial, phase: Float) {
        if (rect.width < 2f || rect.height < 2f) return
        val m = material
        val dp = density
        val cap = rect.minDimension / 2
        val rt = top.coerceIn(0f, cap)
        val rb = bottom.coerceIn(0f, cap)
        roundPath(outline, rect, rt, rb)

        // Bayangan hanya di luar bentuk agar tidak mengotori badan yang tembus pandang.
        if (m.shadow > 0f) {
            clipPath(outline, androidx.compose.ui.graphics.ClipOp.Difference) {
                for (i in 1..5) {
                    val grow = i * 1.3f * dp
                    drawPath(
                        roundPath(inner, rect.inflate(grow).translate(0f, 1.6f * dp), rt + grow, rb + grow),
                        Color.Black.copy(alpha = m.shadow * 0.11f * (6 - i) / 5f),
                    )
                }
            }
        }

        clipPath(outline) {
            val body = 0.12f + 0.86f * m.opacity
            val at = rect.topLeft
            // Badan: tengah lebih bening daripada tepi.
            drawRect(
                Brush.verticalGradient(
                    listOf(m.body.copy(alpha = body * 0.94f), m.body.copy(alpha = body * 0.74f), m.body.copy(alpha = body)),
                    rect.top, rect.bottom,
                ), at, rect.size,
            )
            // Semburat warna dari dua sudut.
            drawRect(
                Brush.linearGradient(
                    listOf(m.tint.copy(0.20f), Color.Transparent, m.tint.copy(0.14f)), rect.topLeft, rect.bottomRight,
                ), at, rect.size,
            )
            if (m.aurora) {
                val shift = sin(phase * 2 * PI).toFloat()
                listOf(
                    Triple(Color(0xFF23D5AB), 0.2f + 0.18f * shift, 1f),
                    Triple(Color(0xFF3A8DFF), 0.55f - 0.2f * shift, 0f),
                    Triple(Color(0xFFB45CFF), 0.85f + 0.1f * shift, 0.9f),
                ).forEach { (color, x, y) ->
                    drawRect(
                        Brush.radialGradient(
                            listOf(color.copy(0.42f * body), Color.Transparent),
                            Offset(rect.left + rect.width * x, rect.top + rect.height * y),
                            (rect.width * 0.42f).coerceAtLeast(1f),
                        ), at, rect.size,
                    )
                }
            }
            if (m.frost > 0f) {
                drawRect(Color.White.copy(alpha = 0.10f * m.frost), at, rect.size)
                drawRect(GRAIN, at, rect.size, alpha = 0.7f * m.frost)
            }
            // Kedalaman: tepi kaca tebal lebih pekat ke arah dalam.
            val depth = (2f + 7f * m.refraction) * dp
            for (i in 1..4) {
                val width = depth * i / 4f
                drawPath(outline, (if (m.light) Color.White else m.tint).copy(alpha = 0.035f * (5 - i) * m.edge),
                    style = Stroke(width * 2))
            }
            // Pantulan utama: kapsul putih lembut yang mengikuti bentuk di bagian atas.
            val inset = 3f * dp
            val gleam = Rect(
                rect.left + inset + rt * 0.22f, rect.top + 1.6f * dp,
                rect.right - inset - rt * 0.22f, rect.top + minOf(rect.height * 0.46f, 30f * dp),
            )
            if (gleam.width > 0f && gleam.height > 0f) {
                drawPath(
                    roundPath(inner, gleam, (rt - inset).coerceAtLeast(0f), gleam.height / 2),
                    Brush.verticalGradient(
                        listOf(Color.White.copy(0.55f * m.highlight), Color.White.copy(0.04f * m.highlight)),
                        gleam.top, gleam.bottom,
                    ),
                )
            }
            // Pantulan sisi kiri dan kanan.
            val side = minOf(rect.width * 0.18f, 26f * dp)
            drawRect(
                Brush.horizontalGradient(listOf(Color.White.copy(0.26f * m.reflection), Color.Transparent), rect.left, rect.left + side),
                at, Size(side, rect.height),
            )
            drawRect(
                Brush.horizontalGradient(listOf(Color.Transparent, Color.White.copy(0.18f * m.reflection)), rect.right - side, rect.right),
                Offset(rect.right - side, rect.top), Size(side, rect.height),
            )
            // Pantulan tipis di bawah.
            drawLine(
                Brush.horizontalGradient(
                    listOf(Color.Transparent, Color.White.copy(0.7f * m.reflection), Color.Transparent), rect.left, rect.right,
                ),
                Offset(rect.left + rb * 0.6f, rect.bottom - 2.2f * dp), Offset(rect.right - rb * 0.6f, rect.bottom - 2.2f * dp),
                1.2f * dp,
            )
            // Dua pita cahaya yang bergerak pelan dengan kecepatan berbeda.
            sweep(rect, phase, 0.16f, 0.16f * m.reflection)
            sweep(rect, (phase * 2 + 0.45f) % 1f, 0.07f, 0.11f * m.reflection)
            shader?.draw(this, rect, rt, rb, phase, m)
            // Pinggiran warna halus seperti cahaya yang terurai di tepi kaca.
            if (m.refraction > 0f) {
                drawPath(roundPath(inner, rect.translate(0.9f * dp, 0.6f * dp), rt, rb),
                    Color(0xFF63E6FF).copy(0.22f * m.refraction), style = Stroke(1.4f * dp))
                drawPath(roundPath(inner, rect.translate(-0.9f * dp, -0.6f * dp), rt, rb),
                    Color(0xFFFF77C8).copy(0.18f * m.refraction), style = Stroke(1.4f * dp))
            }
        }
        // Bibir kaca: terang di kiri atas dan kanan bawah.
        drawPath(
            roundPath(inner, rect.deflate(0.7f * dp), rt - 0.7f * dp, rb - 0.7f * dp),
            Brush.linearGradient(
                listOf(
                    Color.White.copy(0.95f * m.edge), Color.White.copy(0.14f * m.edge),
                    m.tint.copy(0.22f * m.edge), Color.White.copy(0.62f * m.edge),
                ),
                rect.topLeft, rect.bottomRight,
            ),
            style = Stroke(1.3f * dp),
        )
    }

    /** Pita miring yang melintas dari kiri ke kanan. */
    private fun DrawScope.sweep(rect: Rect, at: Float, half: Float, alpha: Float) {
        if (alpha <= 0f) return
        val span = rect.width + rect.height * 2
        val x = rect.left - rect.height + span * at
        val width = (rect.width * half).coerceAtLeast(8f * density)
        drawRect(
            Brush.linearGradient(
                listOf(Color.Transparent, Color.White.copy(alpha), Color.Transparent),
                Offset(x - width, rect.top), Offset(x + width, rect.top + width * 0.7f),
            ), rect.topLeft, rect.size,
        )
    }
}
