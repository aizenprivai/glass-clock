package com.aizen.glassweather.ui.components

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp

/** Temperature → colour scale (°C) used by the range bars and charts. */
object TempColors {
    private val stops = listOf(
        -15.0 to Color(0xFF7B6CF6),
        -5.0 to Color(0xFF5B8DEF),
        3.0 to Color(0xFF4FB3E8),
        10.0 to Color(0xFF5CCDA8),
        17.0 to Color(0xFFF2D04C),
        24.0 to Color(0xFFF59E4A),
        32.0 to Color(0xFFEB5757),
        40.0 to Color(0xFFC2185B),
    )

    fun of(c: Double): Color {
        if (c.isNaN()) return Color.Gray
        if (c <= stops.first().first) return stops.first().second
        for (i in 1 until stops.size) {
            val (t1, c1) = stops[i]
            if (c <= t1) {
                val (t0, c0) = stops[i - 1]
                return lerp(c0, c1, ((c - t0) / (t1 - t0)).toFloat())
            }
        }
        return stops.last().second
    }
}
