package com.notchly.dynamicisland.core

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlin.math.*

enum class Prayer(val label: String) { SUBUH("Subuh"), DZUHUR("Dzuhur"), ASHAR("Ashar"), MAGHRIB("Maghrib"), ISYA("Isya") }

enum class Method(val label: String, val fajr: Double, val isha: Double, val ishaAfterMaghrib: Int, val buffer: Int) {
    KEMENAG("Kemenag RI", 20.0, 18.0, 0, 2),
    MWL("Muslim World League", 18.0, 17.0, 0, 0),
    EGYPT("Mesir", 19.5, 17.5, 0, 0),
    MAKKAH("Umm al-Qura", 18.5, 0.0, 90, 0),
    ISNA("ISNA", 15.0, 15.0, 0, 0),
    KARACHI("Karachi", 18.0, 18.0, 0, 0),
    SINGAPORE("Singapura", 20.0, 18.0, 0, 0),
}

data class PrayerSettings(
    val latitude: Double,
    val longitude: Double,
    val zone: ZoneId,
    val method: Method = Method.KEMENAG,
    val hanafi: Boolean = false,
    val corrections: Map<Prayer, Int> = emptyMap(),
)

data class PrayerAt(val prayer: Prayer, val at: Instant)

/** Perhitungan astronomi di perangkat, tanpa jaringan. Akurasi sekitar satu sampai dua menit. */
object PrayerTimes {
    fun day(date: LocalDate, s: PrayerSettings): List<PrayerAt> {
        val utcNoon = date.atTime(12, 0).atZone(s.zone)
        val offset = utcNoon.offset.totalSeconds / 3600.0
        val d = date.toEpochDay() + 2440587.5 + (12 - offset) / 24.0 - 2451545.0
        val g = rad(357.529 + 0.98560028 * d)
        val q = (280.459 + 0.98564736 * d).mod(360.0)
        val l = rad(q + 1.915 * sin(g) + 0.020 * sin(2 * g))
        val e = rad(23.439 - 0.00000036 * d)
        val ra = (Math.toDegrees(atan2(cos(e) * sin(l), cos(l))) / 15.0).mod(24.0)
        val decl = asin(sin(e) * sin(l))
        var eqt = q / 15.0 - ra
        if (eqt > 12) eqt -= 24 else if (eqt < -12) eqt += 24
        val lat = rad(s.latitude)
        val noon = 12 + offset - s.longitude / 15.0 - eqt

        /** Selisih jam dari tengah hari saat matahari berada [below] derajat di bawah ufuk. */
        fun hours(below: Double): Double? {
            val c = (-sin(rad(below)) - sin(lat) * sin(decl)) / (cos(lat) * cos(decl))
            return if (c < -1 || c > 1) null else Math.toDegrees(acos(c)) / 15.0
        }

        val asrAltitude = Math.toDegrees(atan(1 / ((if (s.hanafi) 2 else 1) + tan(abs(lat - decl)))))
        val maghrib = hours(0.833)?.let { noon + it }
        val times = mapOf(
            Prayer.SUBUH to hours(s.method.fajr)?.let { noon - it },
            Prayer.DZUHUR to noon,
            Prayer.ASHAR to hours(-asrAltitude)?.let { noon + it },
            Prayer.MAGHRIB to maghrib,
            Prayer.ISYA to if (s.method.ishaAfterMaghrib > 0) maghrib?.plus(s.method.ishaAfterMaghrib / 60.0)
            else hours(s.method.isha)?.let { noon + it },
        )
        val start = date.atStartOfDay(s.zone).toInstant()
        return Prayer.entries.mapNotNull { p ->
            val hour = times[p] ?: return@mapNotNull null
            val minutes = ceil(hour * 60).toLong() + s.method.buffer + (s.corrections[p] ?: 0)
            PrayerAt(p, start.plusSeconds(minutes * 60))
        }
    }

    fun next(now: Instant, s: PrayerSettings): PrayerAt? {
        val today = now.atZone(s.zone).toLocalDate()
        return (0L..1L).flatMap { day(today.plusDays(it), s) }.firstOrNull { it.at > now }
    }
}

private fun rad(deg: Double) = Math.toRadians(deg)
