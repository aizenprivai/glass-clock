package com.aizen.glassweather.data

import android.content.Context
import android.location.Geocoder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.withContext
import java.util.Locale

/**
 * Places and their weather. Forecasts and air quality are cached per place as raw JSON, so
 * the app shows the last snapshot instantly (also offline) and refreshes in the background.
 */
class Repository private constructor(private val app: Context) {

    private val cache = app.getSharedPreferences("cache", Context.MODE_PRIVATE)
    private val store = app.getSharedPreferences("places", Context.MODE_PRIVATE)

    private val _saved = MutableStateFlow(Place.listFromJson(store.getString("saved", null)))
    /** Cities the user added, in their chosen order. */
    val saved: StateFlow<List<Place>> = _saved

    fun setSaved(list: List<Place>) {
        _saved.value = list
        store.edit().putString("saved", Place.listToJson(list)).apply()
    }

    fun add(p: Place) {
        if (_saved.value.none { it.id == p.id }) setSaved(_saved.value + p)
    }

    fun remove(id: String) {
        setSaved(_saved.value.filterNot { it.id == id })
        cache.edit().remove("f_$id").remove("f_${id}_t").remove("a_$id").remove("a_${id}_t").apply()
    }

    /** Last known device position (survives restarts; used when no fresh fix comes). */
    fun lastCurrent(): Place? = store.getString("current", null)?.let {
        runCatching { Place.fromJson(org.json.JSONObject(it)) }.getOrNull()
    }

    /** Fresh device position with a city name, falling back to the last one. */
    suspend fun locate(): Place? {
        val loc = Locator.current(app) ?: return lastCurrent()
        val last = lastCurrent()
        // Reuse the name if we barely moved (saves a geocoder call).
        val name = if (last != null && distanceKm(last.lat, last.lon, loc.latitude, loc.longitude) < 2) last.name
        else cityName(loc.latitude, loc.longitude) ?: last?.name ?: ""
        val p = Place(Place.CURRENT, name, "", loc.latitude, loc.longitude)
        store.edit().putString("current", p.toJson().toString()).apply()
        return p
    }

    @Suppress("DEPRECATION")
    private suspend fun cityName(lat: Double, lon: Double): String? = withContext(Dispatchers.IO) {
        runCatching {
            Geocoder(app, Locale.getDefault()).getFromLocation(lat, lon, 1)?.firstOrNull()
                ?.let { it.locality ?: it.subAdminArea ?: it.adminArea }
        }.getOrNull()
    }

    fun cachedForecast(p: Place): Forecast? = cache.getString("f_${p.id}", null)?.let {
        runCatching { Forecast.parse(it, cache.getLong("f_${p.id}_t", 0)) }.getOrNull()
    }

    fun cachedAir(p: Place): AirQuality? = cache.getString("a_${p.id}", null)?.let {
        runCatching { AirQuality.parse(it, cache.getLong("a_${p.id}_t", 0)) }.getOrNull()
    }

    /** Forecast for [p]: the cache if younger than [FRESH_MS] (unless [force]), else the network. */
    suspend fun forecast(p: Place, force: Boolean = false): Forecast {
        val cached = cachedForecast(p)
        if (!force && cached != null && sameSpot(p, "f") && System.currentTimeMillis() - cached.fetchedAt < FRESH_MS) return cached
        val now = System.currentTimeMillis()
        val body = Http.get(Forecast.url(p.lat, p.lon))
        val f = Forecast.parse(body, now) // validate before caching
        cache.edit().putString("f_${p.id}", body).putLong("f_${p.id}_t", now)
            .putString("f_${p.id}_at", "${p.lat},${p.lon}").apply()
        return f
    }

    suspend fun air(p: Place, force: Boolean = false): AirQuality {
        val cached = cachedAir(p)
        if (!force && cached != null && sameSpot(p, "a") && System.currentTimeMillis() - cached.fetchedAt < AIR_FRESH_MS) return cached
        val now = System.currentTimeMillis()
        val body = Http.get(AirQuality.url(p.lat, p.lon))
        val a = AirQuality.parse(body, now)
        cache.edit().putString("a_${p.id}", body).putLong("a_${p.id}_t", now)
            .putString("a_${p.id}_at", "${p.lat},${p.lon}").apply()
        return a
    }

    /** The cached snapshot is for (roughly) the same coordinates (the current place moves). */
    private fun sameSpot(p: Place, kind: String): Boolean {
        val at = cache.getString("${kind}_${p.id}_at", null)?.split(",") ?: return true
        val lat = at.getOrNull(0)?.toDoubleOrNull() ?: return true
        val lon = at.getOrNull(1)?.toDoubleOrNull() ?: return true
        return distanceKm(lat, lon, p.lat, p.lon) < 3
    }

    companion object {
        const val FRESH_MS = 15 * 60_000L
        const val AIR_FRESH_MS = 60 * 60_000L

        @Volatile private var instance: Repository? = null
        fun get(c: Context): Repository =
            instance ?: synchronized(this) { instance ?: Repository(c.applicationContext).also { instance = it } }

        fun distanceKm(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
            val r = 6371.0
            val dLat = Math.toRadians(lat2 - lat1)
            val dLon = Math.toRadians(lon2 - lon1)
            val a = Math.sin(dLat / 2).let { it * it } +
                Math.cos(Math.toRadians(lat1)) * Math.cos(Math.toRadians(lat2)) * Math.sin(dLon / 2).let { it * it }
            return 2 * r * Math.asin(Math.sqrt(a))
        }
    }
}
