package com.aizen.glassclock.clock.domain

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZonedDateTime

/**
 * One alarm as the user set it. Pure data (no Android), so the scheduling rules can be tested and
 * later shared with an iPhone build.
 *
 * [days] is a bit set, bit 0 = Monday … bit 6 = Sunday; 0 means "once" (rings at the next [hour]:[minute]
 * and then turns itself off). [skipDate] skips the occurrence on that date only ("not tomorrow").
 * [snoozeUntil] is the epoch ms of a pending snooze ring, 0 if none.
 */
data class Alarm(
    val id: Int,
    val hour: Int,
    val minute: Int,
    val days: Int = 0,
    val label: String = "",
    val enabled: Boolean = true,
    val vibrate: Boolean = true,
    /** Ringtone URI as a string; empty = the system's default alarm sound. */
    val sound: String = "",
    /** Seconds over which the volume rises to full; 0 = full volume at once. */
    val gradualSeconds: Int = 30,
    val snoozeMinutes: Int = 10,
    val skipDate: LocalDate? = null,
    val snoozeUntil: Long = 0,
) {
    val repeating: Boolean get() = days != 0

    fun ringsOn(day: DayOfWeek): Boolean = days and bit(day) != 0

    /** Next time this alarm rings after [now], snooze excluded; null if it is off. */
    fun nextRing(now: ZonedDateTime): ZonedDateTime? = AlarmSchedule.next(this, now)

    companion object {
        fun bit(day: DayOfWeek): Int = 1 shl (day.value - 1)

        /** Monday to Friday. */
        val WEEKDAYS: Int = (0..4).sumOf { 1 shl it }
        val WEEKEND: Int = (1 shl 5) or (1 shl 6)
        const val EVERY_DAY: Int = 0x7F
    }
}

/** When alarms ring. All times are in the zone of the `now` passed in (the phone's zone). */
object AlarmSchedule {

    /**
     * The first ring strictly after [now], honouring the repeat days and a skipped date.
     * Daylight-saving gaps: a time that doesn't exist that day (02:30 when clocks jump 02:00→03:00)
     * rings at the first valid instant after the gap (03:30). Overlaps (clocks go back) ring once,
     * at the earlier of the two instants.
     */
    fun next(alarm: Alarm, now: ZonedDateTime): ZonedDateTime? {
        if (!alarm.enabled) return null
        val time = LocalTime.of(alarm.hour, alarm.minute)
        // 8 days covers a weekly repeat whose only day is today but whose time has passed.
        for (d in 0L..8L) {
            val date = now.toLocalDate().plusDays(d)
            if (alarm.repeating && !alarm.ringsOn(date.dayOfWeek)) continue
            if (date == alarm.skipDate) continue
            val ring = ZonedDateTime.of(date, time, now.zone)
            if (ring.isAfter(now)) return ring
        }
        return null
    }

    /** Next pending ring of any alarm (snoozes included), as epoch ms, or null. */
    fun nextOfAll(alarms: List<Alarm>, now: ZonedDateTime): Long? = alarms.flatMap { a ->
        listOfNotNull(
            next(a, now)?.toInstant()?.toEpochMilli(),
            a.snoozeUntil.takeIf { it > now.toInstant().toEpochMilli() },
        )
    }.minOrNull()

    /**
     * The alarm after it rang at [now]: a one-time alarm turns off; a skip that has been used up
     * (its date is today or past) is cleared; the snooze is cleared.
     */
    fun afterRing(alarm: Alarm, now: ZonedDateTime): Alarm = alarm.copy(
        enabled = alarm.enabled && alarm.repeating,
        skipDate = alarm.skipDate?.takeIf { it.isAfter(now.toLocalDate()) },
        snoozeUntil = 0,
    )

    /** Time left until [ring], split into hours and minutes (rounded up), for "rings in 7 h 12 min". */
    fun untilText(now: ZonedDateTime, ring: ZonedDateTime): Pair<Long, Long> {
        val minutes = (java.time.Duration.between(now, ring).toMillis() + 59_999) / 60_000
        return minutes / 60 to minutes % 60
    }
}
