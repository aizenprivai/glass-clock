package com.aizen.glassweather.ui.sky

import android.content.res.Resources
import android.graphics.BitmapFactory
import android.util.LruCache
import androidx.annotation.DrawableRes
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import com.aizen.glassweather.R
import com.aizen.glassweather.data.Wmo.Sky

/**
 * Real sky photos (CC0, from Wikimedia Commons; see assets/CREDITS.md) for each kind of weather.
 * Night versions of cloudy skies are the day photo graded darker and bluer, so the same clouds
 * carry on through the evening; clear nights have their own photo, clear dusks a sunset one.
 */
internal object PhotoSky {
    /** One photo and how it's tinted. */
    data class Shot(@DrawableRes val res: Int, val grade: Grade = Grade.NONE)

    enum class Grade { NONE, NIGHT, DIM, DARK, SNOW }

    fun day(sky: Sky): Shot = when (sky) {
        Sky.CLEAR -> Shot(R.drawable.sky_clear_day)
        Sky.PARTLY -> Shot(R.drawable.sky_partly_day)
        Sky.CLOUDY -> Shot(R.drawable.sky_cloudy_day)
        Sky.FOG -> Shot(R.drawable.sky_fog)
        Sky.DRIZZLE -> Shot(R.drawable.sky_rain_day, Grade.DIM)
        Sky.RAIN -> Shot(R.drawable.sky_rain_day, Grade.DARK)
        Sky.SNOW -> Shot(R.drawable.sky_cloudy_day, Grade.SNOW)
        Sky.STORM -> Shot(R.drawable.sky_storm)
    }

    fun night(sky: Sky): Shot = when (sky) {
        Sky.CLEAR -> Shot(R.drawable.sky_clear_night)
        else -> Shot(day(sky).res, Grade.NIGHT)
    }

    /** Dusk photo, only where the sky is open enough to show the colours. */
    fun dusk(sky: Sky): Shot? = if (sky == Sky.CLEAR || sky == Sky.PARTLY) Shot(R.drawable.sky_sunset) else null

    private fun saturation(s: Float) = ColorMatrix().apply { setToSaturation(s) }
    private fun scale(r: Float, g: Float, b: Float) = ColorMatrix(
        floatArrayOf(r, 0f, 0f, 0f, 0f, 0f, g, 0f, 0f, 0f, 0f, 0f, b, 0f, 0f, 0f, 0f, 0f, 1f, 0f),
    )

    private val filters: Map<Grade, ColorFilter?> = mapOf(
        Grade.NONE to null,
        Grade.NIGHT to ColorFilter.colorMatrix(saturation(0.45f).also { it.timesAssign(scale(0.26f, 0.30f, 0.42f)) }),
        Grade.DIM to ColorFilter.colorMatrix(saturation(0.75f).also { it.timesAssign(scale(0.80f, 0.82f, 0.86f)) }),
        Grade.DARK to ColorFilter.colorMatrix(saturation(0.6f).also { it.timesAssign(scale(0.60f, 0.63f, 0.70f)) }),
        Grade.SNOW to ColorFilter.colorMatrix(saturation(0.35f).also { it.timesAssign(scale(1.05f, 1.08f, 1.15f)) }),
    )

    fun filter(g: Grade): ColorFilter? = filters[g]

    // Decoded photos (~10 MB each at full size); a few are enough for the crossfades.
    private val cache = LruCache<Int, ImageBitmap>(4)

    /** Already decoded, or null. */
    fun cached(@DrawableRes res: Int): ImageBitmap? = cache.get(res)

    /** Decodes a photo at about [targetWidth] px wide. Call off the main thread. */
    fun load(resources: Resources, @DrawableRes res: Int, targetWidth: Int): ImageBitmap {
        cache.get(res)?.let { return it }
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeResource(resources, res, bounds)
        var sample = 1
        while (bounds.outWidth / (sample * 2) >= targetWidth) sample *= 2
        val bmp = BitmapFactory.decodeResource(resources, res, BitmapFactory.Options().apply { inSampleSize = sample })
            .asImageBitmap()
        cache.put(res, bmp)
        return bmp
    }
}
