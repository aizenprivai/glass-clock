package com.aizen.glassclock.ui.sky

import android.content.Context
import androidx.annotation.StringRes
import androidx.core.content.edit
import com.aizen.glassclock.R
import java.util.Calendar

/** Kind of sky a photo and its live layers show. */
enum class Sky { CLEAR, PARTLY, CLOUDY, FOG, DRIZZLE, RAIN, SNOW, STORM }

/**
 * The app's background, chosen by the user (no weather involved): [AUTO] follows the time of day on
 * a clear sky (day, golden hour around 07:00 and 19:00, night); the others are fixed skies.
 */
enum class Backdrop(@StringRes val label: Int) {
    AUTO(R.string.bg_auto),
    CLEAR_DAY(R.string.bg_clear_day),
    SUNSET(R.string.bg_sunset),
    CLEAR_NIGHT(R.string.bg_clear_night),
    PARTLY(R.string.bg_partly),
    CLOUDY(R.string.bg_cloudy),
    FOG(R.string.bg_fog),
    RAIN(R.string.bg_rain),
    SNOW(R.string.bg_snow),
    STORM(R.string.bg_storm),
    ;

    /** What [SkyBackground] draws for this choice at [now]. */
    fun scene(now: Long = System.currentTimeMillis()): Scene = when (this) {
        AUTO -> Scene(Sky.CLEAR, SkyTime.of(now, todayAt(now, 7), todayAt(now, 19)))
        CLEAR_DAY -> Scene(Sky.CLEAR, DAY)
        SUNSET -> Scene(Sky.CLEAR, SkyTime(night = 0.25f, golden = 1f, sun = 0.97f))
        CLEAR_NIGHT -> Scene(Sky.CLEAR, NIGHT)
        PARTLY -> Scene(Sky.PARTLY, DAY)
        CLOUDY -> Scene(Sky.CLOUDY, DAY)
        FOG -> Scene(Sky.FOG, DAY)
        RAIN -> Scene(Sky.RAIN, DAY, rain = 0.8f)
        SNOW -> Scene(Sky.SNOW, DAY)
        STORM -> Scene(Sky.STORM, DAY, rain = 1f)
    }

    /** Sky, light of the moment, and how wet the glass cards look (rain backgrounds only). */
    data class Scene(val sky: Sky, val time: SkyTime, val intensity: Float = 0.6f, val rain: Float = 0f)

    companion object {
        private val DAY = SkyTime(night = 0f, golden = 0f, sun = 0.45f)
        private val NIGHT = SkyTime(night = 1f, golden = 0f)
        private const val PREFS = "glass_ui"
        private const val KEY = "backdrop"

        /** Saved choice, [AUTO] by default. */
        fun load(c: Context): Backdrop {
            val name = c.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY, null)
            return entries.firstOrNull { it.name == name } ?: AUTO
        }

        fun save(c: Context, b: Backdrop) {
            c.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit { putString(KEY, b.name) }
        }

        /** Today at [hour]:00, local time. */
        private fun todayAt(now: Long, hour: Int): Long = Calendar.getInstance().apply {
            timeInMillis = now
            set(Calendar.HOUR_OF_DAY, hour)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
    }
}
