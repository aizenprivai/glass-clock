package com.aizen.glassclock

import android.content.Context

/** Tiny SharedPreferences wrapper: location + last weather reading. */
object Prefs {
    private const val FILE = "glass_clock"
    private const val LAT = "lat"
    private const val LON = "lon"
    private const val AUTO = "auto_location"
    private const val WX_TIME = "wx_time"
    private const val WX_JSON = "wx_json"

    /** Readings older than this are hidden rather than shown as current. */
    private const val MAX_AGE_MS = 6L * 3600_000L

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

    fun rainAlert(c: Context) = sp(c).getBoolean("rain_alert", false)

    fun setRainAlert(c: Context, on: Boolean) {
        sp(c).edit().putBoolean("rain_alert", on).apply()
    }

    fun lastRainAlert(c: Context) = sp(c).getLong("rain_alert_last", 0)

    fun setLastRainAlert(c: Context, at: Long) {
        sp(c).edit().putLong("rain_alert_last", at).apply()
    }

    /** City name for these coordinates (≈1 km grid), so the Geocoder isn't asked every time. */
    fun cachedCity(c: Context, lat: Double, lon: Double): String? =
        sp(c).getString(cityKey(lat, lon), null)

    fun cacheCity(c: Context, lat: Double, lon: Double, name: String) {
        sp(c).edit().putString(cityKey(lat, lon), name).apply()
    }

    private fun cityKey(lat: Double, lon: Double) = String.format(java.util.Locale.US, "city_%.2f_%.2f", lat, lon)

    /** Stores the raw Open-Meteo response; [forecast] parses it on demand. */
    fun saveForecast(c: Context, json: String) {
        sp(c).edit().putString(WX_JSON, json).putLong(WX_TIME, System.currentTimeMillis()).apply()
    }

    /** Time of the last successful fetch, 0 if never. */
    fun lastFetch(c: Context): Long = sp(c).getLong(WX_TIME, 0)

    /** Last forecast, or null if none / older than [MAX_AGE_MS] (then "current" would lie). */
    fun forecast(c: Context): Forecast? {
        val s = sp(c)
        val json = s.getString(WX_JSON, null) ?: return null
        val at = s.getLong(WX_TIME, 0)
        if (System.currentTimeMillis() - at > MAX_AGE_MS) return null
        return try {
            Forecast.parse(json, at)
        } catch (e: Exception) {
            null
        }
    }
}
