package com.notchly.dynamicisland.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test

class ActivityManagerTest {
    private val m = ActivityManager()
    private val music = IslandActivity("m", Kind.MEDIA, "Lagu")
    private val call = IslandActivity("c", Kind.CALL, "Ibu")
    private val note = IslandActivity("n", Kind.NOTIFICATION, "Pesan", expiresAt = 100, peek = true)

    @Test fun callBeatsEverything() {
        m.post(music); m.post(note); m.post(call)
        assertEquals("c", m.state.current?.id)
        assertEquals(3, m.state.total)
    }

    @Test fun peekInterruptsMusicThenReturns() {
        m.post(music); m.post(note)
        assertEquals("n", m.state.current?.id)
        assertEquals("m", m.state.second?.id)
        m.expire(100)
        assertEquals("m", m.state.current?.id)
    }

    @Test fun peekDoesNotInterruptCall() {
        m.post(call); m.post(note)
        assertEquals("c", m.state.current?.id)
    }

    @Test fun manualPriorityApplies() {
        m.post(music); m.post(IslandActivity("t", Kind.TIMER, "Timer"))
        assertEquals("m", m.state.current?.id)
        m.setPriority(listOf(Kind.TIMER))
        assertEquals("t", m.state.current?.id)
    }

    @Test fun swipeCyclesAndSurvivesUpdates() {
        m.post(music); m.post(IslandActivity("t", Kind.TIMER, "Timer"))
        m.next()
        m.post(music.copy(text = "baru"))
        assertEquals("t", m.state.current?.id)
        m.previous()
        assertEquals("m", m.state.current?.id)
    }

    @Test fun allOtherActivitiesStayVisible() {
        m.post(IslandActivity("s", Kind.STOPWATCH, "Stopwatch"))
        m.post(IslandActivity("v", Kind.NAVIGATION, "Belok kiri"))
        m.post(music)
        assertEquals("v", m.state.current?.id)
        assertEquals(listOf("m", "s"), m.state.others.map { it.id })
        m.select("s")
        assertEquals("s", m.state.current?.id)
        assertEquals(2, m.state.others.size)
    }

    @Test fun expandedClosesWhenActivityChanges() {
        m.post(music); m.expand(); m.post(call)
        assertFalse(m.state.expanded)
        m.clear()
        assertNull(m.state.current)
    }
}
