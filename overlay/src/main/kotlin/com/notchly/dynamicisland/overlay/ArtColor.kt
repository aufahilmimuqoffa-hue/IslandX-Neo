package com.notchly.dynamicisland.overlay

import android.graphics.Bitmap
import android.graphics.Color
import java.util.WeakHashMap

private val cache = WeakHashMap<Bitmap, Long>()

/** Warna paling menonjol pada sampul lagu, dicerahkan menjadi neon. Null bila sampulnya tak berwarna. */
internal fun neonOf(art: Bitmap): Long? = cache.getOrPut(art) {
    runCatching {
        val source = if (art.config == Bitmap.Config.ARGB_8888) art else art.copy(Bitmap.Config.ARGB_8888, false)
        val small = Bitmap.createScaledBitmap(source, 24, 24, true)
        val weight = FloatArray(24)
        val hue = FloatArray(24)
        val hsv = FloatArray(3)
        for (x in 0 until small.width) for (y in 0 until small.height) {
            Color.colorToHSV(small.getPixel(x, y), hsv)
            if (hsv[1] < 0.22f || hsv[2] < 0.18f) continue
            val bin = (hsv[0] / 15f).toInt().coerceIn(0, 23)
            val w = hsv[1] * hsv[2]
            weight[bin] += w
            hue[bin] += hsv[0] * w
        }
        val best = weight.indices.maxBy { weight[it] }
        if (weight[best] < 2f) 0L
        else Color.HSVToColor(floatArrayOf(hue[best] / weight[best], 0.82f, 1f)).toLong() and 0xFFFFFFFFL
    }.getOrDefault(0L)
}.takeIf { it != 0L }
