package com.notchly.dynamicisland.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import kotlin.math.abs

class PrayerAndLayoutTest {
    private val jakarta = PrayerSettings(-6.1745, 106.8227, ZoneId.of("Asia/Jakarta"))

    @Test fun jakartaEndOfDecember() {
        val times = PrayerTimes.day(LocalDate.of(2026, 12, 29), jakarta)
            .associate { it.prayer to it.at.atZone(jakarta.zone).toLocalTime() }
        fun near(p: Prayer, expected: String) {
            val diff = abs(times.getValue(p).toSecondOfDay() - LocalTime.parse(expected).toSecondOfDay())
            assertTrue("$p ${times[p]} != $expected", diff <= 4 * 60)
        }
        near(Prayer.SUBUH, "04:17")
        near(Prayer.DZUHUR, "11:57")
        near(Prayer.MAGHRIB, "18:11")
    }

    @Test fun nextRollsOverToTomorrow() {
        val late = LocalDate.of(2026, 12, 29).atTime(23, 0).atZone(jakarta.zone).toInstant()
        assertEquals(Prayer.SUBUH, PrayerTimes.next(late, jakarta)?.prayer)
    }

    @Test fun cameraSides() {
        fun side(box: CameraBox?) = Placements.compute(1080, 3f, box, Config()).side
        assertEquals(Side.CENTER, side(CameraBox(500, 20, 580, 100)))
        assertEquals(Side.LEFT, side(CameraBox(40, 20, 120, 100)))
        assertEquals(Side.RIGHT, side(CameraBox(960, 20, 1040, 100)))
        assertEquals(0, Placements.compute(1080, 3f, null, Config()).cameraDp)
    }

    @Test fun stopwatchAccumulates() {
        val w = Stopwatch().start(0).lap(500).stop(1000).start(5000)
        assertEquals(1500, w.elapsed(5500))
        assertEquals(listOf(500L), w.laps)
        assertEquals("00:02", Format.countdown(1001))
    }

    /** Sisi yang dipaksa tidak boleh menempel pada kamera yang ada di tengah. */
    @org.junit.Test fun forcedSideIgnoresCenterCamera() {
        val camera = CameraBox(471, 0, 611, 130)
        listOf(CameraAlign.LEFT, CameraAlign.RIGHT).forEach { align ->
            val place = Placements.compute(1080, 2f, camera, Config(cameraAlign = align))
            org.junit.Assert.assertEquals(16, place.x)
        }
    }
}
