package com.notchly.dynamicisland.overlay.glass

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import com.notchly.dynamicisland.core.GlassSettings
import com.notchly.dynamicisland.core.GlassTint

/**
 * Bahan kaca: semua angka 0..1. Dipakai oleh [GlassRenderer] untuk island, bulatan, dan bilah aplikasi.
 * Pembiasan hanya disimulasikan (cahaya tepi), karena jendela overlay tidak bisa membaca piksel di belakangnya.
 */
data class GlassMaterial(
    /** Warna badan sebelum transparansi. */
    val body: Color,
    val tint: Color,
    val opacity: Float,
    val frost: Float,
    val reflection: Float,
    val highlight: Float,
    val edge: Float,
    val refraction: Float,
    val shadow: Float,
    val gloss: Float,
    val aurora: Boolean,
    /** Kaca terang: teks dan ikon harus gelap. */
    val light: Boolean,
) {
    val content: Color get() = if (light) Color(0xFF0D1220) else Color.White

    companion object {
        fun from(s: GlassSettings): GlassMaterial {
            val tint = Color(if (s.tint == GlassTint.CUSTOM) s.customTint else s.tint.color).copy(alpha = 1f)
            val light = s.tint == GlassTint.CRYSTAL
            val body = if (light) Color(0xFFE9F0FA) else lerp(Color(0xFF0E131D), tint, s.tint.strength.coerceIn(0f, 1f))
            fun p(v: Int) = (v / 100f).coerceIn(0f, 1f)
            return GlassMaterial(
                body = body,
                tint = tint,
                opacity = p(s.opacity),
                frost = s.tint.frost,
                reflection = p(s.reflection),
                highlight = p(s.highlight),
                edge = p(s.edge),
                refraction = p(s.refraction),
                shadow = p(s.shadow),
                gloss = p(s.gloss),
                aurora = s.tint == GlassTint.AURORA,
                light = light,
            )
        }
    }
}
