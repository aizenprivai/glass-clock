package com.aizen.glassweather.data

import org.json.JSONObject

/**
 * Air quality and pollen from Open-Meteo's air-quality API (CAMS). Pollen is only modelled
 * over Europe and in season; missing values are null.
 */
class AirQuality(
    val fetchedAt: Long,
    /** European AQI (0–100+): 0–20 good … 100+ extremely poor. */
    val aqi: Int?,
    val pm25: Double?, val pm10: Double?, val no2: Double?, val ozone: Double?,
    /** Pollen grains/m³ by kind, only the kinds the model provides here. */
    val pollen: Map<Pollen, Double>,
    /** Hourly AQI over the next 48 h: (time, aqi). */
    val hourly: List<Pair<Long, Int>>,
) {
    enum class Pollen(val key: String) {
        GRASS("grass_pollen"), BIRCH("birch_pollen"), ALDER("alder_pollen"),
        MUGWORT("mugwort_pollen"), RAGWEED("ragweed_pollen"), OLIVE("olive_pollen"),
    }

    /** 0 good, 1 fair, 2 moderate, 3 poor, 4 very poor, 5 extremely poor (EEA bands). */
    fun aqiLevel(): Int? = aqi?.let { level(it) }

    companion object {
        fun level(aqi: Int) = when {
            aqi <= 20 -> 0
            aqi <= 40 -> 1
            aqi <= 60 -> 2
            aqi <= 80 -> 3
            aqi <= 100 -> 4
            else -> 5
        }

        /** Pollen intensity 0 none, 1 low, 2 moderate, 3 high, 4 very high (grains/m³, rough EAN bands). */
        fun pollenLevel(kind: Pollen, v: Double): Int {
            val bands = if (kind == Pollen.GRASS || kind == Pollen.MUGWORT || kind == Pollen.RAGWEED)
                doubleArrayOf(1.0, 20.0, 50.0, 150.0) else doubleArrayOf(1.0, 30.0, 100.0, 400.0)
            return bands.count { v >= it }
        }

        fun url(lat: Double, lon: Double) =
            "https://air-quality-api.open-meteo.com/v1/air-quality?latitude=$lat&longitude=$lon" +
                "&current=european_aqi,pm10,pm2_5,nitrogen_dioxide,ozone," +
                Pollen.entries.joinToString(",") { it.key } +
                "&hourly=european_aqi&forecast_days=2&timezone=auto&timeformat=unixtime"

        fun parse(body: String, fetchedAt: Long): AirQuality {
            val j = JSONObject(body)
            val c = j.getJSONObject("current")
            fun d(k: String) = if (c.isNull(k) || !c.has(k)) null else c.optDouble(k).takeUnless { it.isNaN() }
            val hourly = j.optJSONObject("hourly")?.let { h ->
                val t = h.getJSONArray("time")
                val a = h.optJSONArray("european_aqi")
                (0 until t.length()).mapNotNull { i ->
                    if (a == null || a.isNull(i)) null else t.getLong(i) * 1000 to a.getInt(i)
                }
            } ?: emptyList()
            return AirQuality(
                fetchedAt, d("european_aqi")?.toInt(), d("pm2_5"), d("pm10"), d("nitrogen_dioxide"), d("ozone"),
                Pollen.entries.mapNotNull { p -> d(p.key)?.let { p to it } }.toMap(),
                hourly,
            )
        }
    }
}
