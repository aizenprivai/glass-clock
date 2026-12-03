package com.aizen.glassweather.data

import org.json.JSONArray
import org.json.JSONObject
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/**
 * One Open-Meteo forecast snapshot for a place, parsed from the raw JSON (which is what the
 * cache stores). Values are metric (°C, km/h, mm, hPa, m); [Units] converts for display.
 * Times are epoch milliseconds; [zone] is the place's own time zone.
 */
class Forecast(
    val fetchedAt: Long,
    val zone: ZoneId,
    val current: Current,
    /** From 24 h ago to 7 days ahead. */
    val hourly: List<Hour>,
    /** 16 days, starting today. */
    val daily: List<Day>,
    /** 15-min precipitation (mm, each value = the PRECEDING 15 min) over the next 3 h. */
    val rain15: List<Pair<Long, Double>>,
) {
    class Current(
        val time: Long, val temperature: Double, val apparent: Double, val humidity: Int,
        val dewPoint: Double, val precipitation: Double, val code: Int, val isDay: Boolean,
        val cloudCover: Int, val pressure: Double, val windSpeed: Double, val windDir: Int,
        val windGusts: Double, val visibility: Double, val uv: Double,
    )

    class Hour(
        val time: Long, val temperature: Double, val apparent: Double, val humidity: Int,
        val dewPoint: Double, val rainChance: Int, val precipitation: Double, val code: Int,
        val pressure: Double, val visibility: Double, val windSpeed: Double, val windDir: Int,
        val windGusts: Double, val uv: Double, val isDay: Boolean,
    )

    class Day(
        val date: LocalDate, val code: Int, val max: Double, val min: Double,
        val apparentMax: Double, val apparentMin: Double, val sunrise: Long, val sunset: Long,
        /** Seconds of daylight. */
        val daylight: Double, val uvMax: Double, val precipSum: Double, val rainChance: Int,
        val windMax: Double, val gustsMax: Double, val windDir: Int,
    )

    fun today(): Day? {
        val d = LocalDate.now(zone)
        return daily.firstOrNull { it.date == d } ?: daily.firstOrNull()
    }

    /** Hours from the current one onwards. */
    fun upcomingHours(now: Long = System.currentTimeMillis()): List<Hour> =
        hourly.filter { it.time + HOUR > now }

    /** Hours of one local day. */
    fun hoursOf(date: LocalDate): List<Hour> =
        hourly.filter { Instant.ofEpochMilli(it.time).atZone(zone).toLocalDate() == date }

    /** Hourly summary of one day, or null when the hourly data doesn't reach it (beyond 7 days). */
    class DayStats(val avgHumidity: Int, val precip: Double, val hours: Int)

    fun dayStats(date: LocalDate): DayStats? {
        val h = hoursOf(date)
        if (h.size < 12) return null
        return DayStats(
            avgHumidity = Math.round(h.map { it.humidity }.average()).toInt(),
            precip = h.sumOf { if (it.precipitation.isNaN()) 0.0 else it.precipitation },
            hours = h.size,
        )
    }

    /** Precipitation over the past 24 h (mm). */
    fun past24hPrecip(now: Long = System.currentTimeMillis()): Double =
        hourly.filter { it.time in (now - 24 * HOUR) until now }.sumOf { it.precipitation }

    /** Pressure change over the last 3 h (hPa), or null if the snapshot lacks it. */
    fun pressureTrend(now: Long = System.currentTimeMillis()): Double? {
        val then = hourly.lastOrNull { it.time <= now - 3 * HOUR } ?: return null
        return current.pressure - then.pressure
    }

    companion object {
        const val HOUR = 3_600_000L

        private const val CURRENT = "temperature_2m,apparent_temperature,relative_humidity_2m,dew_point_2m," +
            "precipitation,weather_code,is_day,cloud_cover,pressure_msl,wind_speed_10m,wind_direction_10m," +
            "wind_gusts_10m,visibility,uv_index"
        private const val HOURLY = "temperature_2m,apparent_temperature,relative_humidity_2m,dew_point_2m," +
            "precipitation_probability,precipitation,weather_code,pressure_msl,visibility,wind_speed_10m," +
            "wind_direction_10m,wind_gusts_10m,uv_index,is_day"
        private const val DAILY = "weather_code,temperature_2m_max,temperature_2m_min,apparent_temperature_max," +
            "apparent_temperature_min,sunrise,sunset,daylight_duration,uv_index_max,precipitation_sum," +
            "precipitation_probability_max,wind_speed_10m_max,wind_gusts_10m_max,wind_direction_10m_dominant"

        fun url(lat: Double, lon: Double) =
            "https://api.open-meteo.com/v1/forecast?latitude=$lat&longitude=$lon" +
                "&current=$CURRENT&hourly=$HOURLY&daily=$DAILY&minutely_15=precipitation" +
                "&forecast_days=16&past_hours=24&forecast_hours=168&forecast_minutely_15=12" +
                "&timezone=auto&timeformat=unixtime"

        fun parse(body: String, fetchedAt: Long): Forecast {
            val j = JSONObject(body)
            val zone = runCatching { ZoneId.of(j.optString("timezone")) }.getOrDefault(ZoneId.systemDefault())
            val c = j.getJSONObject("current")
            val current = Current(
                c.getLong("time") * 1000, c.d("temperature_2m"), c.d("apparent_temperature"),
                c.optInt("relative_humidity_2m"), c.d("dew_point_2m"), c.d("precipitation", 0.0),
                c.optInt("weather_code", -1), c.optInt("is_day", 1) == 1, c.optInt("cloud_cover"),
                c.d("pressure_msl"), c.d("wind_speed_10m"), c.optInt("wind_direction_10m"),
                c.d("wind_gusts_10m"), c.d("visibility"), c.d("uv_index", 0.0),
            )

            val hourly = j.optJSONObject("hourly")?.let { h ->
                val t = h.getJSONArray("time")
                val a = Arrays(h)
                List(t.length()) { i ->
                    Hour(
                        t.getLong(i) * 1000, a.d("temperature_2m", i), a.d("apparent_temperature", i),
                        a.i("relative_humidity_2m", i), a.d("dew_point_2m", i), a.i("precipitation_probability", i),
                        a.d("precipitation", i, 0.0), a.i("weather_code", i, -1), a.d("pressure_msl", i),
                        a.d("visibility", i), a.d("wind_speed_10m", i), a.i("wind_direction_10m", i),
                        a.d("wind_gusts_10m", i), a.d("uv_index", i, 0.0), a.i("is_day", i, 1) == 1,
                    )
                }
            } ?: emptyList()

            val daily = j.optJSONObject("daily")?.let { d ->
                val t = d.getJSONArray("time")
                val a = Arrays(d)
                List(t.length()) { i ->
                    Day(
                        Instant.ofEpochSecond(t.getLong(i)).atZone(zone).toLocalDate(),
                        a.i("weather_code", i, -1), a.d("temperature_2m_max", i), a.d("temperature_2m_min", i),
                        a.d("apparent_temperature_max", i), a.d("apparent_temperature_min", i),
                        a.l("sunrise", i) * 1000, a.l("sunset", i) * 1000, a.d("daylight_duration", i),
                        a.d("uv_index_max", i, 0.0), a.d("precipitation_sum", i, 0.0),
                        a.i("precipitation_probability_max", i), a.d("wind_speed_10m_max", i),
                        a.d("wind_gusts_10m_max", i), a.i("wind_direction_10m_dominant", i),
                    )
                }
            } ?: emptyList()

            val rain15 = j.optJSONObject("minutely_15")?.let { m ->
                val t = m.getJSONArray("time")
                val p = m.optJSONArray("precipitation")
                List(t.length()) { i -> t.getLong(i) * 1000 to (p?.optDouble(i, 0.0)?.takeUnless { it.isNaN() } ?: 0.0) }
            } ?: emptyList()

            return Forecast(fetchedAt, zone, current, hourly, daily, rain15)
        }

        private fun JSONObject.d(k: String, def: Double = Double.NaN) =
            if (isNull(k)) def else optDouble(k, def)

        /** Column access that tolerates missing variables and nulls. */
        private class Arrays(private val o: JSONObject) {
            private fun arr(k: String): JSONArray? = o.optJSONArray(k)
            fun d(k: String, i: Int, def: Double = Double.NaN): Double =
                arr(k)?.let { if (it.isNull(i)) def else it.optDouble(i, def) } ?: def
            fun i(k: String, i: Int, def: Int = 0): Int =
                arr(k)?.let { if (it.isNull(i)) def else it.optInt(i, def) } ?: def
            fun l(k: String, i: Int): Long = arr(k)?.optLong(i) ?: 0L
        }
    }
}
