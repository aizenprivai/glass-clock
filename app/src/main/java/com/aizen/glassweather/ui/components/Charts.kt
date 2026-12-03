package com.aizen.glassweather.ui.components

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path

/** Shared chart pieces for the hourly strip and the day detail. */
object Charts {
    /** Smooth curve through [pts] (horizontal cubic tangents, so it never overshoots between points). */
    fun smoothPath(pts: List<Offset>): Path = Path().apply {
        if (pts.isEmpty()) return@apply
        moveTo(pts[0].x, pts[0].y)
        for (i in 1 until pts.size) {
            val a = pts[i - 1]
            val b = pts[i]
            val mx = (a.x + b.x) / 2
            cubicTo(mx, a.y, mx, b.y, b.x, b.y)
        }
    }

    /** The area under [line] down to [bottom], for a soft fill. */
    fun fillUnder(line: Path, pts: List<Offset>, bottom: Float): Path = Path().apply {
        addPath(line)
        lineTo(pts.last().x, bottom)
        lineTo(pts.first().x, bottom)
        close()
    }

    /** Stroke brush coloured along x by temperature (°C values). */
    fun tempBrush(celsius: List<Double>, x0: Float, x1: Float): Brush {
        val colors = celsius.map { TempColors.of(it) }
        return if (colors.size > 1) Brush.horizontalGradient(colors, x0, x1) else Brush.linearGradient(listOf(colors[0], colors[0]))
    }

    /** UV band 0 low … 4 extreme (WHO). */
    fun uvLevel(uv: Double): Int = when { uv < 3 -> 0; uv < 6 -> 1; uv < 8 -> 2; uv < 11 -> 3; else -> 4 }

    val UvColors = listOf(Color(0xFF6BD66B), Color(0xFFFFE15A), Color(0xFFFF9F43), Color(0xFFFF5A5A), Color(0xFFB57BFF))
}
