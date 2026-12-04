package com.aizen.glassclock.clock

import com.aizen.glassclock.clock.domain.Alarm
import com.aizen.glassclock.clock.domain.AlarmSchedule
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZonedDateTime

/** When an alarm rings next. Expected values are written out by hand from a calendar. */
class AlarmScheduleTest {
    private val paris = ZoneId.of("Europe/Paris")
    private fun at(y: Int, mo: Int, d: Int, h: Int, mi: Int) = ZonedDateTime.of(LocalDateTime.of(y, mo, d, h, mi), paris)

    // 2026-12-04 is a Friday.
    private val fridayNoon = at(2026, 12, 4, 12, 0)

    @Test
    fun onceLaterTodayOrTomorrow() {
        assertEquals(at(2026, 12, 4, 18, 30), AlarmSchedule.next(Alarm(1, 18, 30), fridayNoon))
        assertEquals(at(2026, 12, 5, 7, 0), AlarmSchedule.next(Alarm(1, 7, 0), fridayNoon))
        // Exactly now is already past: it can't ring in the past, so tomorrow.
        assertEquals(at(2026, 12, 5, 12, 0), AlarmSchedule.next(Alarm(1, 12, 0), fridayNoon))
    }

    @Test
    fun weekdaysSkipTheWeekend() {
        val a = Alarm(1, 7, 0, days = Alarm.WEEKDAYS)
        assertEquals(at(2026, 12, 7, 7, 0), AlarmSchedule.next(a, fridayNoon)) // Monday
        val sat = Alarm(1, 9, 0, days = Alarm.bit(DayOfWeek.SATURDAY))
        assertEquals(at(2026, 12, 5, 9, 0), AlarmSchedule.next(sat, fridayNoon))
    }

    @Test
    fun disabledNeverRings() {
        assertNull(AlarmSchedule.next(Alarm(1, 7, 0, enabled = false), fridayNoon))
    }

    @Test
    fun skipNextJumpsOneOccurrence() {
        val a = Alarm(1, 7, 0, days = Alarm.EVERY_DAY, skipDate = LocalDate.of(2026, 12, 5))
        assertEquals(at(2026, 12, 6, 7, 0), AlarmSchedule.next(a, fridayNoon))
    }

    @Test
    fun snoozeComesFirst() {
        val snooze = fridayNoon.plusMinutes(10).toInstant().toEpochMilli()
        val all = listOf(Alarm(1, 18, 0), Alarm(2, 7, 0, snoozeUntil = snooze))
        assertEquals(snooze, AlarmSchedule.nextOfAll(all, fridayNoon))
    }

    @Test
    fun springForwardGapRingsAfterTheJump() {
        // 2027-03-28 in Paris: 02:00 → 03:00. A 02:30 alarm can't exist that day.
        val r = AlarmSchedule.next(Alarm(1, 2, 30), at(2027, 3, 28, 1, 0))!!
        assertEquals(LocalDate.of(2027, 3, 28), r.toLocalDate())
        assertEquals(3, r.hour)
        assertEquals(30, r.minute)
    }

    @Test
    fun fallBackOverlapRingsOnce() {
        // 2027-10-31: 03:00 → 02:00. 02:30 happens twice; the first (summer time, +02:00) is used.
        val r = AlarmSchedule.next(Alarm(1, 2, 30), at(2027, 10, 31, 1, 0))!!
        assertEquals(2, r.hour)
        assertEquals(7200, r.offset.totalSeconds)
    }

    @Test
    fun afterRingTurnsOffAOneTimeAlarmButKeepsRepeatingOnes() {
        val now = at(2026, 12, 5, 7, 0)
        assertFalse(AlarmSchedule.afterRing(Alarm(1, 7, 0), now).enabled)
        val rep = AlarmSchedule.afterRing(Alarm(1, 7, 0, days = Alarm.EVERY_DAY, snoozeUntil = 5), now)
        assertTrue(rep.enabled)
        assertEquals(0L, rep.snoozeUntil)
    }

    @Test
    fun untilTextRoundsUp() {
        assertEquals(0L to 1L, AlarmSchedule.untilText(fridayNoon, fridayNoon.plusSeconds(10)))
        assertEquals(7L to 12L, AlarmSchedule.untilText(fridayNoon, fridayNoon.plusMinutes(7 * 60 + 11).plusSeconds(30)))
    }
}
