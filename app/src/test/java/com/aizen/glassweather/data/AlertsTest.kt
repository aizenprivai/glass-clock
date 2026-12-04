package com.aizen.glassweather.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/** Notification timing and wording inputs, and the update check's release choice. */
class AlertsTest {
    private val paris = ZoneId.of("Europe/Paris")
    private fun res(name: String) = javaClass.classLoader!!.getResource(name)!!.readText()

    @Test fun nextRunSameDayOrTomorrow() {
        // 05:00 in Paris (UTC+1 in December): 07:00 is later today = 06:00Z.
        assertEquals(Instant.parse("2026-12-03T06:00:00Z"), Alerts.nextRun(Instant.parse("2026-12-03T04:00:00Z"), 7, 0, paris))
        // 08:00: already past → tomorrow 07:00.
        assertEquals(Instant.parse("2026-12-04T06:00:00Z"), Alerts.nextRun(Instant.parse("2026-12-03T07:00:00Z"), 7, 0, paris))
        // Exactly 07:00: the run that just fired must not fire again → tomorrow.
        assertEquals(Instant.parse("2026-12-04T06:00:00Z"), Alerts.nextRun(Instant.parse("2026-12-03T06:00:00Z"), 7, 0, paris))
        // 23:50 with a 00:15 summary: just after midnight = Dec 3 23:15Z.
        assertEquals(Instant.parse("2026-12-03T23:15:00Z"), Alerts.nextRun(Instant.parse("2026-12-03T22:50:00Z"), 0, 15, paris))
    }

    @Test fun nextRunAcrossDaylightSaving() {
        // Clocks go 02:00 → 03:00 on 29 March 2026. From 07:30 CET on the 28th, 07:00 CEST on the 29th
        // is 05:00Z: 22.5 h later, not 24.
        val now = Instant.parse("2026-03-28T06:30:00Z")
        assertEquals(Instant.parse("2026-03-29T05:00:00Z"), Alerts.nextRun(now, 7, 0, paris))
        assertEquals(22L * 3600_000 + 30 * 60_000, Alerts.delayMs(now, 7, 0, paris))
        // 02:30 doesn't exist that night: it moves to 03:30 CEST = 01:30Z.
        assertEquals(Instant.parse("2026-03-29T01:30:00Z"), Alerts.nextRun(Instant.parse("2026-03-29T00:00:00Z"), 2, 30, paris))
    }

    @Test fun rainStartAndEpisodes() {
        val now = 1_800_000_000_000L
        val m = 60_000L
        fun slots(vararg mm: Double) = mm.mapIndexed { i, v -> Nowcast.Slot(now + i * 15 * m, v) }
        // Wet from the third slot: starts in 30 min (within 35) → that slot's start.
        assertEquals(now + 30 * m, Alerts.rainStart(slots(0.0, 0.0, 0.5, 0.8, 0.2), now))
        // Starts in 45 min: too far for now (the next check will catch it).
        assertNull(Alerts.rainStart(slots(0.0, 0.0, 0.0, 0.5), now))
        // Already raining, or dry: nothing to announce.
        assertNull(Alerts.rainStart(slots(0.4, 0.4), now))
        assertNull(Alerts.rainStart(slots(0.0, 0.05, 0.0), now))
        // First hour from the start: 0.5 + 0.8 + 0.2 = 1.5 mm.
        assertEquals(1.5, Alerts.firstHourMm(slots(0.0, 0.0, 0.5, 0.8, 0.2), now + 30 * m), 1e-9)

        val start = now + 30 * m
        assertTrue(Alerts.isNewEpisode(start, 0))
        assertFalse(Alerts.isNewEpisode(start, start))
        assertFalse(Alerts.isNewEpisode(start + 20 * m, start)) // the forecast moved a bit
        assertTrue(Alerts.isNewEpisode(start + 120 * m, start)) // a later shower
    }

    @Test fun morningFromFixture() {
        // Paris, 3 Dec 2026: overcast (3), 5.7 → 11.0 °C, 0 mm, 18 %, wind max 8 km/h (not windy).
        val m = Alerts.morning(Forecast.parse(res("forecast.json"), 0), LocalDate.of(2026, 12, 3))!!
        assertEquals(3, m.code)
        assertEquals(5.7, m.min, 1e-9)
        assertEquals(11.0, m.max, 1e-9)
        assertEquals(0.0, m.precip, 1e-9)
        assertEquals(18, m.rainChance)
        assertNull(m.windMax)
    }

    @Test fun updateVersionCodes() {
        assertEquals(160, UpdateCheck.code("weather-v1.6"))
        assertEquals(210, UpdateCheck.code("weather-v2.1"))
        assertNull(UpdateCheck.code("v7.0")) // Glass Clock's own releases
        assertNull(UpdateCheck.code("build-3"))
    }

    @Test fun newestWeatherRelease() {
        // Glass Clock's v7.0 first, a draft 1.8 and a prerelease 1.7 to skip: 1.6 wins, with its APK link.
        val u = UpdateCheck.newest(res("releases.json"))!!
        assertEquals("1.6", u.version)
        assertEquals(160, u.code)
        assertEquals("https://github.com/aizenprivai/glass-clock/releases/download/weather-v1.6/glass-weather-1.6.apk", u.url)
    }
}
