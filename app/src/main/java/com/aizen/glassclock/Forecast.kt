package com.aizen.glassclock

import org.json.JSONObject

/**
 * Parsed Open-Meteo response. The raw JSON is what's stored (Prefs), so every consumer
 * (widget rows, forecast screen, weather widget, rain alert) reads the same snapshot.
 * All times are epoch milliseconds.
 */
class Forecast(
    val fetchedAt: Long,
    val current: Current,
    val hourly: List<Hour>,
    val daily: List<Day>,
    /** 15-min precipitation (mm) over the next ~3 h. */
    val rain15: List<Pair<Long, Double>>,
) {
    class Current(val temperature: Double, val code: Int, val isDay: Boolean)
    class Hour(val time: Long, val temperature: Double, val code: Int, val rainChance: Int, val isDay: Boolean)
    class Day(
        val time: Long, val code: Int, val max: Double, val min: Double, val rainChance: Int,
        val sunrise: Long, val sunset: Long,
    )

    /** Today's entry (the day containing now), if the snapshot still covers it. */
    fun today(now: Long = System.currentTimeMillis()): Day? =
        daily.lastOrNull { it.time <= now } ?: daily.firstOrNull()

    /** Hours from the current one onwards. */
    fun upcomingHours(now: Long = System.currentTimeMillis()): List<Hour> =
        hourly.filter { it.time + 3_600_000L > now }

    /** Next sunrise/sunset instants in order: (time, isSunrise). */
    fun sunEvents(): List<Pair<Long, Boolean>> =
        daily.flatMap { listOf(it.sunrise to true, it.sunset to false) }.sortedBy { it.first }

    companion object {
        /** Query parameters for everything the app shows. */
        const val QUERY =
            "current=temperature_2m,weather_code,is_day" +
                "&hourly=temperature_2m,weather_code,precipitation_probability,is_day" +
                "&daily=weather_code,temperature_2m_max,temperature_2m_min,precipitation_probability_max,sunrise,sunset" +
                "&minutely_15=precipitation" +
                "&forecast_days=7&forecast_hours=25&forecast_minutely_15=12" +
                "&timezone=auto&timeformat=unixtime"

        fun parse(body: String, fetchedAt: Long): Forecast {
            val j = JSONObject(body)
            val c = j.getJSONObject("current")
            val current = Current(c.getDouble("temperature_2m"), c.getInt("weather_code"), c.optInt("is_day", 1) == 1)

            val hourly = j.optJSONObject("hourly")?.let { h ->
                val t = h.getJSONArray("time")
                List(t.length()) { i ->
                    Hour(
                        t.getLong(i) * 1000,
                        h.getJSONArray("temperature_2m").optDouble(i, Double.NaN),
                        h.getJSONArray("weather_code").optInt(i, -1),
                        h.getJSONArray("precipitation_probability").optInt(i, 0),
                        h.getJSONArray("is_day").optInt(i, 1) == 1,
                    )
                }
            } ?: emptyList()

            val daily = j.optJSONObject("daily")?.let { d ->
                val t = d.getJSONArray("time")
                List(t.length()) { i ->
                    Day(
                        t.getLong(i) * 1000,
                        d.getJSONArray("weather_code").optInt(i, -1),
                        d.getJSONArray("temperature_2m_max").optDouble(i, Double.NaN),
                        d.getJSONArray("temperature_2m_min").optDouble(i, Double.NaN),
                        d.getJSONArray("precipitation_probability_max").optInt(i, 0),
                        d.getJSONArray("sunrise").optLong(i) * 1000,
                        d.getJSONArray("sunset").optLong(i) * 1000,
                    )
                }
            } ?: emptyList()

            val rain15 = j.optJSONObject("minutely_15")?.let { m ->
                val t = m.getJSONArray("time")
                val p = m.getJSONArray("precipitation")
                List(t.length()) { i -> t.getLong(i) * 1000 to p.optDouble(i, 0.0) }
            } ?: emptyList()

            return Forecast(fetchedAt, current, hourly, daily, rain15)
        }
    }
}
