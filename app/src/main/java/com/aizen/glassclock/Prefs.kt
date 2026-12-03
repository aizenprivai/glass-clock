package com.aizen.glassclock

import android.content.Context

/** Tiny SharedPreferences wrapper: location + last weather reading. */
object Prefs {
    private const val FILE = "glass_clock"
    private const val LAT = "lat"
    private const val LON = "lon"
    private const val AUTO = "auto_location"
    private const val WX_TEMP = "wx_temp"
    private const val WX_CODE = "wx_code"
    private const val WX_TIME = "wx_time"
    private const val SUN = "sun"

    /** Readings older than this are hidden rather than shown as current. */
    private const val MAX_AGE_MS = 6L * 3600_000L

    data class Weather(val temperature: Double, val code: Int, val fetchedAt: Long)

    private fun sp(c: Context) = c.getSharedPreferences(FILE, Context.MODE_PRIVATE)

    fun hasLocation(c: Context) = sp(c).contains(LAT) && sp(c).contains(LON)

    fun location(c: Context): Pair<Double, Double>? {
        if (!hasLocation(c)) return null
        val s = sp(c)
        return Double.fromBits(s.getLong(LAT, 0)) to Double.fromBits(s.getLong(LON, 0))
    }

    fun setLocation(c: Context, lat: Double, lon: Double) {
        sp(c).edit().putLong(LAT, lat.toRawBits()).putLong(LON, lon.toRawBits())
            .remove(WX_TIME).apply()
    }

    /** Location from a GPS/network fix: keeps the last weather reading. */
    fun setFix(c: Context, lat: Double, lon: Double) {
        sp(c).edit().putLong(LAT, lat.toRawBits()).putLong(LON, lon.toRawBits()).apply()
    }

    fun isAuto(c: Context) = sp(c).getBoolean(AUTO, false)

    fun setAuto(c: Context, on: Boolean) {
        sp(c).edit().putBoolean(AUTO, on).apply()
    }

    /** Weather is on when there's a location or we're allowed to find one. */
    fun weatherEnabled(c: Context) = hasLocation(c) || isAuto(c)

    fun clearLocation(c: Context) {
        sp(c).edit().clear().apply()
    }

    fun saveWeather(c: Context, temperature: Double, code: Int) {
        sp(c).edit()
            .putLong(WX_TEMP, temperature.toRawBits())
            .putInt(WX_CODE, code)
            .putLong(WX_TIME, System.currentTimeMillis())
            .apply()
    }

    /** Sunrise/sunset instants (epoch ms) for today and tomorrow, from the last fetch. */
    fun saveSun(c: Context, times: List<Long>) {
        sp(c).edit().putString(SUN, times.joinToString(",")).apply()
    }

    fun sun(c: Context): List<Long> =
        sp(c).getString(SUN, null)?.split(',')?.mapNotNull { it.toLongOrNull() } ?: emptyList()

    /** Time of the last successful fetch, 0 if never. */
    fun lastFetch(c: Context): Long = sp(c).getLong(WX_TIME, 0)

    fun weather(c: Context): Weather? {
        val s = sp(c)
        if (!s.contains(WX_TIME)) return null
        val at = s.getLong(WX_TIME, 0)
        if (System.currentTimeMillis() - at > MAX_AGE_MS) return null
        return Weather(Double.fromBits(s.getLong(WX_TEMP, 0)), s.getInt(WX_CODE, -1), at)
    }
}
