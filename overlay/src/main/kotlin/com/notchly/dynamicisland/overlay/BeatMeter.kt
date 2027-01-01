package com.notchly.dynamicisland.overlay

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.media.audiofx.Visualizer
import android.os.SystemClock
import androidx.compose.runtime.mutableStateOf
import kotlin.math.hypot

/**
 * Tingkat suara per pita dari keluaran audio perangkat, untuk equalizer yang mengikuti ketukan.
 * Tidak merekam apa pun. Bila izin tidak ada atau perangkat menolak, [levels] tetap null.
 */
object BeatMeter {
    const val BANDS = 9
    val levels = mutableStateOf<FloatArray?>(null)
    private var visualizer: Visualizer? = null
    private var users = 0
    private var peak = 40f
    private var heard = 0L

    fun start(context: Context) {
        users++
        if (visualizer != null) return
        if (context.checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) return
        runCatching {
            Visualizer(0).apply {
                captureSize = Visualizer.getCaptureSizeRange()[1].coerceAtMost(512)
                setDataCaptureListener(object : Visualizer.OnDataCaptureListener {
                    override fun onWaveFormDataCapture(v: Visualizer?, data: ByteArray?, rate: Int) = Unit
                    override fun onFftDataCapture(v: Visualizer?, data: ByteArray?, rate: Int) {
                        if (data != null) read(data)
                    }
                }, Visualizer.getMaxCaptureRate(), false, true)
                enabled = true
            }
        }.onSuccess { visualizer = it }
    }

    fun stop() {
        if (--users > 0) return
        users = 0
        visualizer?.let { runCatching { it.enabled = false; it.release() } }
        visualizer = null
        levels.value = null
    }

    private fun read(fft: ByteArray) {
        val bins = fft.size / 2 - 1
        if (bins < BANDS) return
        val raw = FloatArray(BANDS)
        // Pita logaritmik: nada rendah mendapat batang sendiri.
        var from = 1
        for (band in 0 until BANDS) {
            val to = maxOf(from + 1, Math.pow(bins.toDouble(), (band + 1.0) / BANDS).toInt())
            var sum = 0f
            for (i in from until minOf(to, bins + 1)) sum = maxOf(sum, hypot(fft[2 * i].toFloat(), fft[2 * i + 1].toFloat()))
            raw[band] = sum
            from = to
        }
        val loudest = raw.max()
        val now = SystemClock.elapsedRealtime()
        if (loudest > 1f) heard = now
        if (now - heard > 1500) {
            levels.value = null
            return
        }
        peak = maxOf(loudest, peak * 0.97f, 24f)
        val old = levels.value
        levels.value = FloatArray(BANDS) { i ->
            val next = (raw[i] / peak).coerceIn(0f, 1f)
            val previous = old?.get(i) ?: 0f
            // Naik cepat, turun pelan.
            if (next > previous) next else previous * 0.72f + next * 0.28f
        }
    }
}
