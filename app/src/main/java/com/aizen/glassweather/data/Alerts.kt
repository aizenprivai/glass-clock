package com.aizen.glassweather.data

import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime

/**
 * The pure part of the notifications: when the morning summary runs next, whether a coming rain
 * is a new episode, and the morning numbers. No Android here, so it is unit-tested.
 */
object Alerts {
    /** Warn about rain starting within this many minutes (the check runs every ~30 min). */
    const val RAIN_HORIZON_MIN = 35
    /** Two starts closer than this are the same rain episode (the forecast shifts between fetches). */
    const val SAME_EPISODE_MS = 60 * 60_000L
    /** Mention the wind in the summary from this speed (km/h, max of the day). */
    const val WINDY_KMH = 40.0

    /** Next [hour]:[minute] strictly after [now] in [zone] (handles midnight and DST: a skipped time moves forward). */
    fun nextRun(now: Instant, hour: Int, minute: Int, zone: ZoneId): Instant {
        val local = now.atZone(zone)
        var t: ZonedDateTime = local.toLocalDate().atTime(hour, minute).atZone(zone)
        if (!t.toInstant().isAfter(now)) t = local.toLocalDate().plusDays(1).atTime(hour, minute).atZone(zone)
        return t.toInstant()
    }

    fun delayMs(now: Instant, hour: Int, minute: Int, zone: ZoneId): Long =
        Duration.between(now, nextRun(now, hour, minute, zone)).toMillis()

    /** Start (epoch ms) of rain coming within [RAIN_HORIZON_MIN], or null (dry, or already raining). */
    fun rainStart(slots: List<Nowcast.Slot>, now: Long): Long? {
        val st = Nowcast.state(slots, now)
        if (st !is Nowcast.State.StartsIn || st.minutes > RAIN_HORIZON_MIN) return null
        return slots.firstOrNull { it.mm >= Nowcast.WET }?.start
    }

    /** Whether rain starting at [start] deserves a notification, given the last one sent at [lastStart] (0 = never). */
    fun isNewEpisode(start: Long, lastStart: Long): Boolean =
        lastStart == 0L || kotlin.math.abs(start - lastStart) >= SAME_EPISODE_MS

    /** mm expected in the first hour from [start]. */
    fun firstHourMm(slots: List<Nowcast.Slot>, start: Long): Double =
        slots.filter { it.start >= start && it.start < start + 60 * 60_000L }.sumOf { it.mm }

    /** What the morning summary says, as numbers; the worker turns it into text. */
    class Morning(val code: Int, val min: Double, val max: Double, val precip: Double, val rainChance: Int, val windMax: Double?)

    fun morning(f: Forecast, date: LocalDate = LocalDate.now(f.zone)): Morning? {
        val d = f.today(date) ?: return null
        return Morning(d.code, d.min, d.max, d.precipSum, d.rainChance, d.windMax.takeIf { it >= WINDY_KMH })
    }
}
