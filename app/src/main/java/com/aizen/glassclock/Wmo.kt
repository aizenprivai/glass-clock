package com.aizen.glassclock

/** WMO weather interpretation codes (as returned by Open-Meteo) → short label + icon. */
object Wmo {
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
