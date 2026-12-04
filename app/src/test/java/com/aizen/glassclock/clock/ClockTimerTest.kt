package com.aizen.glassclock.clock

import com.aizen.glassclock.clock.domain.ClockTimer
import com.aizen.glassclock.clock.domain.Durations
import com.aizen.glassclock.clock.domain.Stopwatch
import org.junit.Assert.assertEquals
import org.junit.Test

class ClockTimerTest {
    @Test
    fun timerRunsPausesAndResumes() {
        var t = ClockTimer(1, "", 60_000)
        t = t.start(1_000)
        assertEquals(ClockTimer.State.RUNNING, t.state)
        assertEquals(50_000, t.remaining(11_000))
        t = t.pause(11_000)
        assertEquals(50_000, t.remaining(99_000)) // frozen while paused
        t = t.start(100_000)
        assertEquals(40_000, t.remaining(110_000))
        t = t.plusMinute(110_000)
        assertEquals(100_000, t.remaining(110_000))
        assertEquals(60_000, t.reset().remaining(0))
    }

    @Test
    fun stopwatchLaps() {
        var s = Stopwatch().start(0)
        s = s.lap(10_000).lap(25_000).pause(30_000)
        assertEquals(30_000, s.elapsed(99_000))
        assertEquals(listOf(10_000L, 15_000L), s.lapDurations())
        s = s.start(40_000)
        assertEquals(35_000, s.elapsed(45_000))
    }

    @Test
    fun formats() {
        assertEquals("5:00", Durations.clock(299_001))
        assertEquals("1:00:00", Durations.clock(3_600_000))
    }
}
