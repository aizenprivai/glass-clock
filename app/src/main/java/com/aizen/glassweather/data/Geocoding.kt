package com.aizen.glassweather.data

import org.json.JSONObject
import java.net.URLEncoder

/** City search through Open-Meteo's geocoding API (GeoNames data). */
object Geocoding {

    fun url(query: String, language: String) =
        "https://geocoding-api.open-meteo.com/v1/search?name=${URLEncoder.encode(query.trim(), "UTF-8")}" +
            "&count=10&language=$language&format=json"

    fun parse(body: String): List<Place> {
        val results = JSONObject(body).optJSONArray("results") ?: return emptyList()
        return List(results.length()) { i ->
            val r = results.getJSONObject(i)
            Place(
                id = "g" + r.getLong("id"),
                name = r.getString("name"),
                region = listOfNotNull(r.optString("admin1").ifBlank { null }, r.optString("country").ifBlank { null })
                    .joinToString(", "),
                lat = r.getDouble("latitude"),
                lon = r.getDouble("longitude"),
            )
        }
    }

    suspend fun search(query: String, language: String): List<Place> =
        if (query.trim().length < 2) emptyList() else parse(Http.get(url(query, language)))
}
