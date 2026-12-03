package com.aizen.glassweather.ui.sky

import android.provider.Settings
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import com.aizen.glassweather.data.Wmo.Sky
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.PI
import kotlin.math.floor
import kotlin.math.sin
import kotlin.random.Random

/**
 * Full-screen sky: a real photo for the weather (see [PhotoSky]) that drifts and zooms very
 * slowly, crossfading to its night version and, on clear evenings, to a sunset. Rain, snow, fog
 * and lightning are drawn live on top. One Canvas, animated from a frame clock read only in the
 * draw phase, so animating never recomposes the screen; the photo itself is just a texture draw.
 *
 * [intensity] 0..1 scales rain/snow density; [wind] (km/h) slants the rain and speeds the drift.
 * When [animate] is false (setting, or the system "remove animations"), the scene is frozen.
 */
@Composable
fun SkyBackground(
    sky: Sky,
    time: SkyTime,
    modifier: Modifier = Modifier,
    intensity: Float = 0.6f,
    wind: Float = 10f,
    animate: Boolean = true,
    /** Fixed clock for previews/tests (seconds); null = live. */
    fixedTime: Float? = null,
) {
    val context = LocalContext.current
    val systemAnimations = remember {
        Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) > 0f
    }
    val clock: State<Float> = if (fixedTime != null || !animate || !systemAnimations) {
        remember(fixedTime) { mutableFloatStateOf(fixedTime ?: 20f) }
    } else {
        produceState(0f) {
            val start = withFrameNanos { it }
            while (true) withFrameNanos { now -> value = (now - start) / 1e9f }
        }
    }
    val scene = remember(sky, intensity) { Scene.build(sky, intensity) }
    val (top, bottom) = SkyPalette.colors(sky, time)

    // Which photos show, and how much: day underneath, sunset and night fading in over it.
    val night = time.night
    val dusk = PhotoSky.dusk(sky)
    val duskA = if (dusk != null) (time.golden * 1.2f - 0.2f).coerceIn(0f, 1f) * (1f - night * 0.6f) else 0f
    val dayShot = PhotoSky.day(sky)
    val nightShot = PhotoSky.night(sky)
    val widthPx = with(LocalDensity.current) { LocalConfiguration.current.screenWidthDp.toFloat() * density }.toInt()
    val dayImg = photo(dayShot, widthPx, night < 0.98f)
    val duskImg = if (dusk != null) photo(dusk, widthPx, duskA > 0.01f) else null
    val nightImg = photo(nightShot, widthPx, night > 0.02f)

    Canvas(modifier.clipToBounds()) {
        val t by clock
        // Fallback gradient while the photos decode (first frame only).
        drawRect(Brush.verticalGradient(listOf(top, bottom)))
        val drift = driftOf(t, wind)
        dayImg?.let { drawPhoto(it, drift, 1f, PhotoSky.filter(dayShot.grade)) }
        if (duskImg != null && duskA > 0.01f) drawPhoto(duskImg, drift, duskA, null)
        if (nightImg != null && night > 0.02f) drawPhoto(nightImg, drift, night, PhotoSky.filter(nightShot.grade))
        if (sky == Sky.CLEAR || sky == Sky.PARTLY) drawSunGlow(time, t)
        if (scene.fog) drawFog(t)
        if (scene.drops > 0) drawRain(scene, t, wind, night)
        if (scene.flakes > 0) drawSnow(scene, t)
        if (scene.storm) drawLightning(t)
        // Bright photos (fog, snow, white clouds) get a light veil so white text stays readable.
        val veil = scrim(sky) * (1f - night)
        if (veil > 0f) drawRect(Color.Black.copy(alpha = veil))
        // Darker towards the bottom so the cards read well on any photo.
        drawRect(Brush.verticalGradient(0.45f to Color.Transparent, 1f to Color(0x59000000)))
    }
}

/** How much to darken each day photo for legibility. */
private fun scrim(sky: Sky): Float = when (sky) {
    Sky.FOG -> 0.32f
    Sky.SNOW -> 0.28f
    Sky.PARTLY -> 0.22f
    Sky.CLEAR -> 0.06f
    Sky.CLOUDY -> 0.1f
    else -> 0f
}

/** Decodes [shot] off the main thread once [needed]; null until ready. */
@Composable
private fun photo(shot: PhotoSky.Shot, widthPx: Int, needed: Boolean): ImageBitmap? {
    val resources = LocalContext.current.resources
    var img by remember(shot.res) { mutableStateOf(PhotoSky.cached(shot.res)) }
    LaunchedEffect(shot.res, needed) {
        if (needed && img == null) {
            img = withContext(Dispatchers.IO) { runCatching { PhotoSky.load(resources, shot.res, widthPx) }.getOrNull() }
        }
    }
    return img
}

/** Slow "Ken Burns" move: zoom 1.08–1.14 and a gentle sideways drift, faster with wind. */
private class Drift(val zoom: Float, val dx: Float, val dy: Float)

private fun driftOf(t: Float, wind: Float): Drift {
    val speed = 1f + (wind / 40f).coerceIn(0f, 1.5f)
    val a = t * speed * (2f * PI.toFloat() / 90f)
    return Drift(zoom = 1.11f + 0.03f * sin(a * 0.7f), dx = 0.03f * sin(a), dy = 0.012f * sin(a * 0.5f + 1f))
}

private fun DrawScope.drawPhoto(img: ImageBitmap, d: Drift, alpha: Float, filter: androidx.compose.ui.graphics.ColorFilter?) {
    // Cover the canvas (crop), then zoom and drift around the centre.
    val s = maxOf(size.width / img.width, size.height / img.height) * d.zoom
    val w = img.width * s
    val h = img.height * s
    val x = (size.width - w) / 2f + d.dx * size.width
    val y = (size.height - h) / 2f + d.dy * size.height
    drawImage(
        img,
        dstOffset = IntOffset(x.toInt(), y.toInt()),
        dstSize = IntSize(w.toInt(), h.toInt()),
        alpha = alpha.coerceIn(0f, 1f),
        colorFilter = filter,
    )
}

/** On an arc: low on the left at sunrise, highest at midday, low on the right at sunset. */
private fun DrawScope.sunCenter(progress: Float) = Offset(
    size.width * (0.12f + 0.76f * progress),
    size.height * (0.2f - 0.14f * sin(PI.toFloat() * progress)),
)

/** Soft sun glow where the sun is, by day, over the clear and partly cloudy photos. */
private fun DrawScope.drawSunGlow(time: SkyTime, t: Float) {
    val a = ((0.6f - time.night) / 0.3f).coerceIn(0f, 1f)
    if (a <= 0f) return
    val c = sunCenter(time.sun)
    val r = size.width * (0.75f + 0.03f * sin(t * 0.5f))
    val warm = androidx.compose.ui.graphics.lerp(Color(0xFFFFF4D6), Color(0xFFFFC38A), time.golden)
    drawCircle(Brush.radialGradient(0f to warm.copy(alpha = 0.55f * a), 0.12f to warm.copy(alpha = 0.3f * a),
        1f to Color.Transparent, center = c, radius = r), r, c)
}

/** Particles for one kind of sky, generated once. */
private class Scene(val fog: Boolean, val storm: Boolean, val drops: Int, val drizzle: Boolean, val flakes: Int) {
    val rnd = Random(7)

    // Rain in three depths: 0 far (thin, slow, faint) … 2 near (longer, faster, brighter).
    val dropX = FloatArray(drops) { rnd.nextFloat() }
    val dropY = FloatArray(drops) { rnd.nextFloat() }
    val dropLayer = IntArray(drops) { val k = rnd.nextFloat(); if (k < 0.5f) 0 else if (k < 0.85f) 1 else 2 }
    val dropV = FloatArray(drops) { 0.85f + rnd.nextFloat() * 0.3f }

    val flakeX = FloatArray(flakes) { rnd.nextFloat() }
    val flakeY = FloatArray(flakes) { rnd.nextFloat() }
    val flakeR = FloatArray(flakes) { 1.2f + rnd.nextFloat() * 2.8f }
    val flakeV = FloatArray(flakes) { 0.6f + rnd.nextFloat() * 0.8f }
    val flakeP = FloatArray(flakes) { rnd.nextFloat() * 6.28f }

    companion object {
        fun build(sky: Sky, intensity: Float): Scene = when (sky) {
            Sky.FOG -> Scene(true, false, 0, false, 0)
            Sky.DRIZZLE -> Scene(false, false, (50 + 40 * intensity).toInt(), true, 0)
            Sky.RAIN -> Scene(false, false, (80 + 80 * intensity).toInt(), false, 0)
            Sky.SNOW -> Scene(false, false, 0, false, (50 + 90 * intensity).toInt())
            Sky.STORM -> Scene(false, true, 160, false, 0)
            else -> Scene(false, false, 0, false, 0)
        }
    }
}

private fun DrawScope.drawFog(t: Float) {
    val h = size.height
    for (k in 0 until 3) {
        val y = h * (0.35f + k * 0.2f)
        val dx = sin(t * 0.04f + k * 1.7f) * size.width * 0.2f
        drawRect(
            Brush.verticalGradient(listOf(Color(0x00FFFFFF), Color(0x30E8ECF0), Color(0x00FFFFFF)), y, y + h * 0.28f),
            topLeft = Offset(-size.width * 0.3f + dx, y),
            size = Size(size.width * 1.6f, h * 0.28f),
        )
    }
}

private fun DrawScope.drawRain(s: Scene, t: Float, wind: Float, night: Float) {
    val d = density
    val h = size.height
    val w = size.width
    val slant = (wind / 70f).coerceIn(0.04f, 0.4f) // horizontal px per vertical px
    val base = if (night > 0.5f) Color(0xFFC4D0E4) else Color.White
    for (i in 0 until s.drops) {
        val layer = s.dropLayer[i]
        val v = (if (s.drizzle) 420f else 900f) * d * (0.7f + layer * 0.35f) * s.dropV[i]
        val len = (if (s.drizzle) 7f else 14f) * d * (0.7f + layer * 0.5f)
        val alpha = (if (s.drizzle) 0.7f else 1f) * (0.12f + layer * 0.11f)
        val width = (0.6f + layer * 0.3f) * d
        val span = h + len
        val y = ((s.dropY[i] * span + t * v) % span) - len
        val x = ((s.dropX[i] * w + y * slant) % w + w) % w
        drawLine(base.copy(alpha = alpha), Offset(x, y), Offset(x + len * slant, y + len), strokeWidth = width, cap = StrokeCap.Round)
    }
}

private fun DrawScope.drawSnow(s: Scene, t: Float) {
    val d = density
    val h = size.height
    val w = size.width
    for (i in 0 until s.flakes) {
        val r = s.flakeR[i] * d
        val span = h + 2 * r
        val y = ((s.flakeY[i] * span + t * 50f * d * s.flakeV[i]) % span) - r
        val x = s.flakeX[i] * w + sin(t * (0.6f + s.flakeV[i] * 0.5f) + s.flakeP[i]) * 14f * d
        val c = Offset(x, y)
        // Near (big) flakes are soft, far ones crisp.
        if (s.flakeR[i] > 3f) {
            drawCircle(Brush.radialGradient(listOf(Color(0xCCFFFFFF), Color(0x00FFFFFF)), c, r * 1.6f), r * 1.6f, c)
        } else {
            drawCircle(Color.White.copy(alpha = 0.5f + 0.4f * (s.flakeR[i] / 3f)), r, c)
        }
    }
}

private fun lightningEnvelope(t: Float): Float {
    val period = 7f
    val p = (t / period) - floor(t / period)
    return when {
        p < 0.035f -> 1f - p / 0.035f
        p in 0.08f..0.13f -> 0.7f * (1f - (p - 0.08f) / 0.05f)
        else -> 0f
    }
}

/** Double flash every ~7 s, with a bolt whose shape changes each time. */
private fun DrawScope.drawLightning(t: Float) {
    val env = lightningEnvelope(t)
    if (env <= 0f) return
    drawRect(Color(0xFFE6ECFF).copy(alpha = 0.28f * env))
    val r = Random(floor(t / 7f).toInt())
    val path = Path()
    var x = size.width * (0.2f + r.nextFloat() * 0.6f)
    var y = size.height * 0.05f
    path.moveTo(x, y)
    while (y < size.height * 0.45f) {
        x += (r.nextFloat() - 0.5f) * 60f * density
        y += (18f + r.nextFloat() * 26f) * density
        path.lineTo(x, y)
    }
    drawPath(path, Color.White.copy(alpha = env), style = Stroke(width = 2.5f * density, cap = StrokeCap.Round, join = StrokeJoin.Round))
}
