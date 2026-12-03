package com.aizen.glassweather.data

import com.aizen.glassweather.R

/** WMO weather interpretation codes (as returned by Open-Meteo) → label, widget icon, sky. */
object Wmo {
    /** What the animated sky and the drawn icons show. */
    enum class Sky { CLEAR, PARTLY, CLOUDY, FOG, DRIZZLE, RAIN, SNOW, STORM }

    fun sky(code: Int): Sky = when (code) {
        0, 1 -> Sky.CLEAR
        2 -> Sky.PARTLY
        3 -> Sky.CLOUDY
        45, 48 -> Sky.FOG
        51, 53, 55, 56, 57 -> Sky.DRIZZLE
        61, 63, 65, 66, 67, 80, 81, 82 -> Sky.RAIN
        71, 73, 75, 77, 85, 86 -> Sky.SNOW
        95, 96, 99 -> Sky.STORM
        else -> Sky.CLOUDY
    }

    /** Rough strength 0..1 for rain/snow density (light / moderate / heavy codes). */
    fun intensity(code: Int): Float = when (code) {
        51, 56, 61, 66, 71, 80, 85 -> 0.35f
        53, 63, 73, 81, 95 -> 0.65f
        55, 57, 65, 67, 75, 82, 86, 96, 99 -> 1f
        else -> 0.5f
    }

    fun label(code: Int): Int = when (code) {
        0 -> R.string.wx_clear
        1 -> R.string.wx_mostly_clear
        2 -> R.string.wx_partly_cloudy
        3 -> R.string.wx_overcast
        45, 48 -> R.string.wx_fog
        51, 53, 55 -> R.string.wx_drizzle
        56, 57, 66, 67 -> R.string.wx_freezing_rain
        61, 63, 65 -> R.string.wx_rain
        71, 73, 75, 77, 85, 86 -> R.string.wx_snow
        80, 81, 82 -> R.string.wx_showers
        95, 96, 99 -> R.string.wx_thunderstorm
        else -> R.string.wx_unknown
    }

    fun icon(code: Int, isDay: Boolean = true): Int = when (code) {
        0, 1 -> if (isDay) R.drawable.ic_sun else R.drawable.ic_moon
        2 -> if (isDay) R.drawable.ic_partly else R.drawable.ic_partly_night
        3 -> R.drawable.ic_cloud
        45, 48 -> R.drawable.ic_fog
        51, 53, 55, 56, 57, 61, 63, 65, 66, 67, 80, 81, 82 -> R.drawable.ic_rain
        71, 73, 75, 77, 85, 86 -> R.drawable.ic_snow
        95, 96, 99 -> R.drawable.ic_storm
        else -> R.drawable.ic_cloud
    }
}
