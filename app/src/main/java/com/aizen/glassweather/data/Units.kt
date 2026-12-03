package com.aizen.glassweather.data

import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.roundToInt

/** Display units, chosen in Settings. Data is always metric; conversion happens here only. */
data class Units(
    val temp: Temp = Temp.C,
    val wind: Wind = Wind.KMH,
    val precip: Precip = Precip.MM,
    val pressure: Pressure = Pressure.HPA,
    /** null = follow the system's 12/24 h setting. */
    val use24h: Boolean? = null,
) {
    enum class Temp { C, F }
    enum class Wind { KMH, MS, MPH, KN }
    enum class Precip { MM, IN }
    enum class Pressure { HPA, INHG, MMHG }

    fun tempValue(c: Double): Double = if (temp == Temp.F) c * 9 / 5 + 32 else c

    /** "12°" (unit implied by the setting, like most weather apps). */
    fun temp(c: Double): String = if (c.isNaN()) "--°" else "${tempValue(c).roundToInt()}°"

    fun windValue(kmh: Double): Double = when (wind) {
        Wind.KMH -> kmh
        Wind.MS -> kmh / 3.6
        Wind.MPH -> kmh / 1.609344
        Wind.KN -> kmh / 1.852
    }

    fun windUnit(): String = when (wind) {
        Wind.KMH -> "km/h"
        Wind.MS -> "m/s"
        Wind.MPH -> "mph"
        Wind.KN -> "kn"
    }

    fun wind(kmh: Double): String = if (kmh.isNaN()) "--" else "${windValue(kmh).roundToInt()} ${windUnit()}"

    fun precip(mm: Double): String = when (precip) {
        Precip.MM -> if (mm < 10) String.format(Locale.getDefault(), "%.1f mm", mm) else "${mm.roundToInt()} mm"
        Precip.IN -> String.format(Locale.getDefault(), "%.2f in", mm / 25.4)
    }

    fun pressure(hpa: Double): String = if (hpa.isNaN()) "--" else when (pressure) {
        Pressure.HPA -> "${hpa.roundToInt()} hPa"
        Pressure.INHG -> String.format(Locale.getDefault(), "%.2f inHg", hpa * 0.0295299830714)
        Pressure.MMHG -> "${(hpa * 0.750061683).roundToInt()} mmHg"
    }

    /** Visibility in km, or miles with imperial wind units. */
    fun visibility(m: Double): String {
        if (m.isNaN()) return "--"
        return if (wind == Wind.MPH) {
            val mi = m / 1609.344
            if (mi < 10) String.format(Locale.getDefault(), "%.1f mi", mi) else "${mi.roundToInt()} mi"
        } else {
            val km = m / 1000
            if (km < 10) String.format(Locale.getDefault(), "%.1f km", km) else "${km.roundToInt()} km"
        }
    }

    fun is24h(systemDefault: Boolean) = use24h ?: systemDefault

    fun timeFormatter(systemDefault: Boolean): DateTimeFormatter =
        DateTimeFormatter.ofPattern(if (is24h(systemDefault)) "HH:mm" else "h:mm a")

    /** Short hour label for the hourly strip: "14" / "2 PM". */
    fun hourFormatter(systemDefault: Boolean): DateTimeFormatter =
        DateTimeFormatter.ofPattern(if (is24h(systemDefault)) "HH'h'" else "h a")

    companion object {
        fun at(ms: Long, zone: ZoneId) = Instant.ofEpochMilli(ms).atZone(zone)

        /** 16-point compass label for a direction in degrees (where the wind comes FROM). */
        fun compass(deg: Int, french: Boolean): String {
            val en = arrayOf("N", "NNE", "NE", "ENE", "E", "ESE", "SE", "SSE", "S", "SSW", "SW", "WSW", "W", "WNW", "NW", "NNW")
            val fr = arrayOf("N", "NNE", "NE", "ENE", "E", "ESE", "SE", "SSE", "S", "SSO", "SO", "OSO", "O", "ONO", "NO", "NNO")
            val i = (((deg % 360) + 360) % 360 * 16 + 180) / 360 % 16
            return (if (french) fr else en)[i]
        }
    }
}
