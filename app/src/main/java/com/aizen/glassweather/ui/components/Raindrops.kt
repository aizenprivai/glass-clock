package com.aizen.glassweather.ui.components

import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import com.aizen.glassweather.ui.theme.LocalReduceMotion
import kotlin.random.Random

/** How wet the glass is: 0 dry … 1 pouring. Set by the page from the current weather. */
val LocalRain = compositionLocalOf { 0f }

/**
 * Water droplets sitting on the glass when it rains: each one darkens its top edge, catches light
 * on its lower rim and has a small specular dot, like a drop refracting the sky. A few larger ones
 * slowly slide down. Drawn over the card's content.
 */
fun Modifier.raindrops(seed: Int = 1): Modifier = composed {
    val rain = LocalRain.current
    if (rain <= 0f) return@composed this
    val reduce = LocalReduceMotion.current
    val drops = remember(seed, rain) { Drops.make(seed, rain) }
    val clock = if (reduce) {
        remember { mutableFloatStateOf(0f) }
    } else {
        produceState(0f) {
            val start = withFrameNanos { it }
            while (true) withFrameNanos { value = (it - start) / 1e9f }
        }
    }
    drawWithCache {
        // Drops that stay put are recorded once per size; only the sliding few redraw each frame.
        val still = obtainGraphicsLayer().apply { record { drawDrops(drops, 0f, moving = false) } }
        onDrawWithContent {
            drawContent()
            drawLayer(still)
            val t by clock
            drawDrops(drops, t, moving = true)
        }
    }
}

private class Drops(n: Int, r: Random) {
    val x = FloatArray(n) { r.nextFloat() }
    val y = FloatArray(n) { r.nextFloat() }
    val size = FloatArray(n) { val k = r.nextFloat(); 1.2f + k * k * k * 5.5f } // mostly tiny, a few big
    val stretch = FloatArray(n) { 1f + r.nextFloat() * 0.25f }
    /** Sliding speed (fraction of height per second); 0 = stays put. */
    val slide = FloatArray(n) { i -> if (size[i] > 5f && r.nextFloat() < 0.45f) 0.012f + r.nextFloat() * 0.02f else 0f }

    companion object {
        fun make(seed: Int, rain: Float) = Drops((40 + 90 * rain).toInt(), Random(seed * 31 + 5))
    }
}

private fun DrawScope.drawDrops(d: Drops, t: Float, moving: Boolean) {
    val dp = density
    for (i in d.x.indices) {
        val r = d.size[i] * dp
        val sliding = d.slide[i] > 0f
        if (sliding != moving) continue
        val yy = if (sliding) (d.y[i] + t * d.slide[i]) % 1.15f - 0.05f else d.y[i]
        val c = Offset(d.x[i] * size.width, yy * size.height)
        val h = r * d.stretch[i] * (if (sliding) 1.2f else 1f)
        if (sliding) {
            // Thin wet trail left behind.
            drawRect(Color(0x14FFFFFF), Offset(c.x - r * 0.25f, c.y - r * 9f), Size(r * 0.5f, r * 9f))
        }
        // Soft shadow under the drop.
        drawOval(Color(0x26000000), Offset(c.x - r, c.y - h + r * 0.35f), Size(2 * r, 2 * h))
        // Body: dark top, bright lower rim (refraction of the sky above).
        drawOval(
            Brush.verticalGradient(
                0f to Color(0x30000000), 0.55f to Color(0x10FFFFFF), 1f to Color(0x8CFFFFFF),
                startY = c.y - h, endY = c.y + h,
            ),
            Offset(c.x - r, c.y - h), Size(2 * r, 2 * h),
        )
        // Rim.
        drawOval(Color(0x33FFFFFF), Offset(c.x - r, c.y - h), Size(2 * r, 2 * h),
            style = androidx.compose.ui.graphics.drawscope.Stroke(width = 0.6f * dp))
        // Specular highlight.
        if (r > 2f * dp) drawCircle(Color(0xD9FFFFFF), r * 0.22f, Offset(c.x - r * 0.35f, c.y - h * 0.4f))
    }
}
