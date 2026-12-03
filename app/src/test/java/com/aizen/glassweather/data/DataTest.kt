package com.aizen.glassweather.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/** Parsing against real Open-Meteo responses (Paris, 3 Dec 2026), units, moon. */
class DataTest {
    private fun res(name: String) = javaClass.classLoader!!.getResource(name)!!.readText()

    @Test fun forecastParses() {
        val f = Forecast.parse(res("forecast.json"), 0)
        assertEquals(ZoneId.of("Europe/Paris"), f.zone)
        assertEquals(10.7, f.current.temperature, 1e-9)
        assertEquals(3, f.current.code)
        assertEquals(72, f.hourly.size)  // 24 h back + 48 h ahead
        assertEquals(16, f.daily.size)
        assertEquals(12, f.rain15.size)
        val d0 = f.daily[0]
        assertEquals(LocalDate.of(2026, 12, 3), d0.date)
        assertEquals(11.0, d0.max, 1e-9)
        assertEquals(5.7, d0.min, 1e-9)
        assertEquals(1796282704_000L, d0.sunrise)
    }

    @Test fun dayStatsFromHourly() {
        val f = Forecast.parse(res("forecast.json"), 0)
        // Dec 3: 24 hourly humidities summing to 2087 → 86.96 → 87 %; no rain that day.
        val d3 = f.dayStats(LocalDate.of(2026, 12, 3))!!
        assertEquals(24, d3.hours)
        assertEquals(87, d3.avgHumidity)
        assertEquals(0.0, d3.precip, 1e-9)
        // Dec 4: 2047 / 24 = 85.29 → 85 %.
        assertEquals(85, f.dayStats(LocalDate.of(2026, 12, 4))!!.avgHumidity)
        // Dec 2 has only its last 8 hours in the snapshot (0.2 + 0.1 mm): too few for a summary.
        assertEquals(null, f.dayStats(LocalDate.of(2026, 12, 2)))
    }

    @Test fun pressureTrendUsesThreeHoursAgo() {
        val f = Forecast.parse(res("forecast.json"), 0)
        val trend = f.pressureTrend(now = f.current.time)
        assertNotNull(trend)
        // 1034.9 now vs the hourly value at or before t − 3 h (from the fixture).
        assertEquals(1034.9 - PRESSURE_3H_AGO, trend!!, 0.05)
    }

    @Test fun airQualityParses() {
        val a = AirQuality.parse(res("air.json"), 0)
        assertEquals(56, a.aqi)
        assertEquals(2, a.aqiLevel()) // 41–60 = moderate
        assertEquals(13.7, a.pm25!!, 1e-9)
        assertEquals(6, a.pollen.size)
        assertEquals(48, a.hourly.size)
    }

    @Test fun geocodingParses() {
        val list = Geocoding.parse(res("geo.json"))
        assertEquals(5, list.size)
        val lyon = list[0]
        assertEquals("g2996944", lyon.id)
        assertEquals("Lyon", lyon.name)
        assertEquals("Auvergne-Rhône-Alpes, France", lyon.region)
    }

    @Test fun units() {
        val us = Units(temp = Units.Temp.F, wind = Units.Wind.MPH, precip = Units.Precip.IN, pressure = Units.Pressure.INHG)
        assertEquals("68°", us.temp(20.0))
        assertEquals("-4°", us.temp(-20.0))
        assertEquals("10 m/s", Units(wind = Units.Wind.MS).wind(36.0))
        assertEquals("27 kn", Units(wind = Units.Wind.KN).wind(50.0))
        assertEquals("31 mph", us.wind(50.0))
        assertTrue(us.pressure(1013.25).startsWith("29") && us.pressure(1013.25).endsWith("92 inHg"))
        assertEquals("760 mmHg", Units(pressure = Units.Pressure.MMHG).pressure(1013.25))
        assertTrue(us.visibility(16093.44).startsWith("10 mi"))
    }

    @Test fun compass() {
        assertEquals("N", Units.compass(0, false))
        assertEquals("N", Units.compass(359, false))
        assertEquals("E", Units.compass(90, false))
        assertEquals("SW", Units.compass(225, false))
        assertEquals("SO", Units.compass(225, true))
        assertEquals("NNE", Units.compass(22, false))
    }

    @Test fun moonPhases() {
        // Published times (UTC): new moon 2024-01-11 11:57, full moon 2024-01-25 17:54.
        val newMoon = Moon.phase(Instant.parse("2024-01-11T11:57:00Z"))
        assertTrue("new moon phase $newMoon", newMoon < 0.02 || newMoon > 0.98)
        assertEquals(0.5, Moon.phase(Instant.parse("2024-01-25T17:54:00Z")), 0.02)
        assertEquals(4, Moon.phaseIndex(0.5))
        assertEquals(1.0, Moon.illumination(0.5), 1e-9)
    }

    @Test fun placesRoundTrip() {
        val list = listOf(Place("g1", "Lyon", "France", 45.75, 4.85), Place("g2", "Brest", "", 48.39, -4.49))
        assertEquals(list, Place.listFromJson(Place.listToJson(list)))
    }

    private companion object {
        const val PRESSURE_3H_AGO = 1034.6 // hourly pressure_msl at 13:00, read from the fixture
    }

    @Test fun nowcast() {
        val now = 1_000_000_000_000L
        val m = 60_000L
        fun slots(vararg mm: Double) = mm.mapIndexed { i, v -> Nowcast.Slot(now + i * 15 * m, v) }
        assertEquals(Nowcast.State.Dry, Nowcast.state(slots(0.0, 0.0, 0.05)))
        assertEquals(Nowcast.State.StartsIn(30), Nowcast.state(slots(0.0, 0.0, 0.4, 0.8), now))
        assertEquals(Nowcast.State.StopsIn(45), Nowcast.state(slots(0.5, 0.3, 0.2, 0.0), now))
        assertEquals(Nowcast.State.AllWindow, Nowcast.state(slots(0.5, 0.3)))
        assertEquals(Nowcast.State.Dry, Nowcast.state(emptyList()))
    }
}
