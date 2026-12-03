package com.aizen.glassweather.ui.sky

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import com.aizen.glassweather.data.Wmo.Sky

/**
 * Light of the moment: [night] 0 = full day … 1 = full night, [golden] 0..1 = dawn/dusk glow.
 * Computed from the place's sunrise/sunset so each city gets its own sky.
 */
data class SkyTime(
    val night: Float,
    val golden: Float,
    /** Sun's way across the sky: 0 at sunrise … 1 at sunset (drives its position on the arc). */
    val sun: Float = 0.65f,
) {
    companion object {
        private const val TWILIGHT = 50 * 60_000f // ± around sunrise/sunset

        fun of(now: Long, sunrise: Long, sunset: Long): SkyTime {
            if (sunrise == 0L || sunset == 0L) return SkyTime(0f, 0f)
            fun ramp(t: Long, edge: Long): Float = ((t - edge) / TWILIGHT).coerceIn(-1f, 1f) // -1 before … 1 after
            val r = ramp(now, sunrise)
            val s = ramp(now, sunset)
            // Day amount: rises across sunrise, falls across sunset.
            val day = ((r + 1) / 2) * ((1 - s) / 2)
            val golden = maxOf(1 - kotlin.math.abs(r), 1 - kotlin.math.abs(s))
            val sun = ((now - sunrise).toFloat() / (sunset - sunrise)).coerceIn(0f, 1f)
            return SkyTime(night = 1 - day.coerceIn(0f, 1f), golden = golden.coerceIn(0f, 1f), sun = sun)
        }
    }
}

/** Gradient colours (top, bottom) of the sky. */
object SkyPalette {
    private fun c(v: Long) = Color(v)

    private val day = mapOf(
        Sky.CLEAR to (c(0xFF2C7BD0) to c(0xFF8FC6F2)),
        Sky.PARTLY to (c(0xFF3877BC) to c(0xFF9CC1E2)),
        Sky.CLOUDY to (c(0xFF5D6C7E) to c(0xFFA6B3C1)),
        Sky.FOG to (c(0xFF7A8591) to c(0xFFC3CAD1)),
        Sky.DRIZZLE to (c(0xFF4E5C6D) to c(0xFF8A97A5)),
        Sky.RAIN to (c(0xFF38455A) to c(0xFF6E7C8E)),
        Sky.SNOW to (c(0xFF7D93AB) to c(0xFFD3DCE6)),
        Sky.STORM to (c(0xFF1D2431) to c(0xFF424B5B)),
    )
    private val night = mapOf(
        Sky.CLEAR to (c(0xFF050A1C) to c(0xFF1E2A54)),
        Sky.PARTLY to (c(0xFF0A1127) to c(0xFF263159)),
        Sky.CLOUDY to (c(0xFF151A25) to c(0xFF323A49)),
        Sky.FOG to (c(0xFF1B1F27) to c(0xFF3C424C)),
        Sky.DRIZZLE to (c(0xFF111721) to c(0xFF2B3341)),
        Sky.RAIN to (c(0xFF0D121B) to c(0xFF252D3A)),
        Sky.SNOW to (c(0xFF192132) to c(0xFF455169)),
        Sky.STORM to (c(0xFF06080E) to c(0xFF1E232F)),
    )
    private val goldenTop = c(0xFF3E3A82)
    private val goldenBottom = c(0xFFF39A6A)

    /** How much the dawn/dusk colours show through, per sky. */
    private fun goldenStrength(sky: Sky) = when (sky) {
        Sky.CLEAR -> 0.75f
        Sky.PARTLY -> 0.6f
        Sky.CLOUDY, Sky.FOG, Sky.SNOW -> 0.3f
        else -> 0.2f
    }

    fun colors(sky: Sky, t: SkyTime): Pair<Color, Color> {
        val d = day.getValue(sky)
        val n = night.getValue(sky)
        var top = lerp(d.first, n.first, t.night)
        var bottom = lerp(d.second, n.second, t.night)
        val g = t.golden * goldenStrength(sky)
        top = lerp(top, goldenTop, g * 0.55f)
        bottom = lerp(bottom, goldenBottom, g)
        return top to bottom
    }
}
