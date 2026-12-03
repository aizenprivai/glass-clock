package com.aizen.glassweather.data

import org.json.JSONArray
import org.json.JSONObject

/** A place shown in the app: the device's position ([CURRENT]) or a saved city. */
data class Place(
    val id: String,
    val name: String,
    val region: String = "",
    val lat: Double,
    val lon: Double,
) {
    val isCurrent get() = id == CURRENT

    fun toJson(): JSONObject = JSONObject()
        .put("id", id).put("name", name).put("region", region).put("lat", lat).put("lon", lon)

    companion object {
        const val CURRENT = "current"

        fun fromJson(o: JSONObject) = Place(
            o.getString("id"), o.getString("name"), o.optString("region"),
            o.getDouble("lat"), o.getDouble("lon"),
        )

        fun listToJson(list: List<Place>): String = JSONArray().apply { list.forEach { put(it.toJson()) } }.toString()

        fun listFromJson(s: String?): List<Place> = runCatching {
            val a = JSONArray(s ?: return emptyList())
            List(a.length()) { fromJson(a.getJSONObject(it)) }
        }.getOrDefault(emptyList())
    }
}
