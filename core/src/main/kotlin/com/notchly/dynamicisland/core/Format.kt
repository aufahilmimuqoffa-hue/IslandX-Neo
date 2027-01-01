package com.notchly.dynamicisland.core

import java.util.Locale

object Format {
    fun duration(millis: Long): String {
        val s = millis.coerceAtLeast(0) / 1000
        return if (s >= 3600) String.format(Locale.ROOT, "%d:%02d:%02d", s / 3600, s / 60 % 60, s % 60)
        else String.format(Locale.ROOT, "%02d:%02d", s / 60, s % 60)
    }

    /** Hitung mundur dibulatkan ke atas agar tidak menampilkan 00:00 terlalu dini. */
    fun countdown(millis: Long) = duration(millis.coerceAtLeast(0) + 999)
}

/** Stopwatch murni: waktu diberikan dari luar agar dapat diuji. */
data class Stopwatch(val startedAt: Long? = null, val stored: Long = 0, val laps: List<Long> = emptyList()) {
    val running get() = startedAt != null
    fun elapsed(now: Long) = stored + (startedAt?.let { now - it } ?: 0)
    fun start(now: Long) = if (running) this else copy(startedAt = now)
    fun stop(now: Long) = copy(startedAt = null, stored = elapsed(now))
    fun lap(now: Long) = if (running) copy(laps = laps + elapsed(now)) else this
}
