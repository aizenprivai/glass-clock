package com.aizen.glassweather.ui.sky

import android.graphics.RuntimeShader
import android.os.Build
import android.provider.Settings
import androidx.annotation.RequiresApi
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInspectionMode
import com.aizen.glassweather.data.Wmo.Sky
import kotlin.math.PI
import kotlin.math.floor
import kotlin.math.sin
import kotlin.random.Random

/**
 * Full-screen animated sky: gradient for the hour (dawn/day/dusk/night), sun or moon and stars,
 * drifting cloud layers, rain, snow, lightning, fog. Everything is drawn on one Canvas from a
 * frame clock read only in the draw phase, so animating never recomposes the screen.
 *
 * [intensity] 0..1 scales rain/snow density; [wind] (km/h) slants the rain and speeds clouds.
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
            val start = withFrameNanosSafe { it }
            while (true) {
                withFrameNanosSafe { now -> value = (now - start) / 1e9f }
            }
        }
    }
    val scene = remember(sky, intensity) { Scene.build(sky, intensity) }
    val (top, bottom) = SkyPalette.colors(sky, time)

    // A shader that fails to compile or bind on some GPU falls back to the plain renderer.
    var shaderBroken by remember { mutableStateOf(false) }
    if (Build.VERSION.SDK_INT >= 33 && !LocalInspectionMode.current && !shaderBroken) {
        RealisticSky(sky, time, modifier, intensity, wind, clock, top, bottom) { shaderBroken = true }
        return
    }
    Canvas(modifier.clipToBounds()) {
        val t by clock
        drawRect(Brush.verticalGradient(listOf(top, bottom)))
        val night = time.night
        if (night > 0.05f && scene.stars) drawStars(scene, t, night)
        if (scene.sun) {
            // Crossfade around twilight so sun and moon never sit on top of each other.
            val sunA = ((0.65f - night) / 0.25f).coerceIn(0f, 1f)
            val moonA = ((night - 0.45f) / 0.25f).coerceIn(0f, 1f)
            if (sunA > 0f) drawSun(t, sunA, sky == Sky.PARTLY, time.sun)
            if (moonA > 0f) drawMoon(moonA)
        }
        drawClouds(scene, t, night, wind)
        if (scene.fog) drawFog(t)
        if (scene.drops > 0) drawRain(scene, t, wind, night)
        if (scene.flakes > 0) drawSnow(scene, t)
        if (scene.storm) drawLightning(t, flash = true)
    }
}

/** How each kind of sky looks in the shader: cloud cover/darkness, rain, snow, fog. */
private class Look(val cover: Float, val dark: Float, val rain: Float, val snow: Float, val fog: Float, val celestial: Float)

private fun look(sky: Sky, intensity: Float) = when (sky) {
    Sky.CLEAR -> Look(0.12f, 0f, 0f, 0f, 0f, 1f)
    Sky.PARTLY -> Look(0.45f, 0.05f, 0f, 0f, 0f, 1f)
    Sky.CLOUDY -> Look(0.85f, 0.3f, 0f, 0f, 0f, 0.35f)
    Sky.FOG -> Look(0.6f, 0.15f, 0f, 0f, 0.8f, 0.25f)
    Sky.DRIZZLE -> Look(0.88f, 0.45f, 0.25f + 0.2f * intensity, 0f, 0f, 0.15f)
    Sky.RAIN -> Look(0.95f, 0.65f, 0.45f + 0.5f * intensity, 0f, 0f, 0.1f)
    Sky.SNOW -> Look(0.85f, 0.2f, 0f, 0.4f + 0.5f * intensity, 0f, 0.15f)
    Sky.STORM -> Look(1f, 0.9f, 0.9f, 0f, 0f, 0f)
}

/** Android 13+: the whole sky is one AGSL shader (see [SKY_SHADER]); the bolt stays a path on top. */
@RequiresApi(33)
@Composable
private fun RealisticSky(
    sky: Sky, time: SkyTime, modifier: Modifier, intensity: Float, wind: Float,
    clock: State<Float>, top: Color, bottom: Color, onBroken: () -> Unit,
) {
    val shader = remember { runCatching { RuntimeShader(SKY_SHADER) }.getOrNull() }
    if (shader == null) {
        LaunchedEffect(Unit) { onBroken() }
        return
    }
    val brush = remember(shader) { ShaderBrush(shader) }
    val l = remember(sky, intensity) { look(sky, intensity) }
    Canvas(modifier.clipToBounds()) {
        val t by clock
        val night = time.night
        val sunA = ((0.65f - night) / 0.25f).coerceIn(0f, 1f) * l.celestial
        val moonA = ((night - 0.45f) / 0.25f).coerceIn(0f, 1f) * l.celestial
        val sun = sunCenter(time.sun)
        val moon = moonCenter()
        val flash = if (sky == Sky.STORM) lightningEnvelope(t) else 0f
        try {
            shader.setFloatUniform("res", size.width, size.height)
            shader.setFloatUniform("time", t)
            shader.setFloatUniform("night", night)
            shader.setFloatUniform("golden", time.golden)
            shader.setFloatUniform("sun", sun.x, sun.y)
            shader.setFloatUniform("sunVis", sunA)
            shader.setFloatUniform("moon", moon.x, moon.y)
            shader.setFloatUniform("moonVis", moonA)
            shader.setFloatUniform("cover", l.cover)
            shader.setFloatUniform("dark", l.dark)
            shader.setFloatUniform("rain", l.rain)
            shader.setFloatUniform("snow", l.snow)
            shader.setFloatUniform("fog", l.fog)
            shader.setFloatUniform("flash", flash)
            shader.setFloatUniform("wind", (wind / 60f).coerceIn(0f, 1f))
            shader.setFloatUniform("skyTop", top.red, top.green, top.blue)
            shader.setFloatUniform("skyBottom", bottom.red, bottom.green, bottom.blue)
        } catch (e: IllegalArgumentException) {
            onBroken()
            return@Canvas
        }
        drawRect(brush)
        if (flash > 0f) drawLightning(t, flash = false)
    }
}

private suspend inline fun <R> withFrameNanosSafe(crossinline f: (Long) -> R): R =
    androidx.compose.runtime.withFrameNanos { f(it) }

/** Particles and layout for one kind of sky, generated once. */
private class Scene(
    val stars: Boolean, val sun: Boolean, val fog: Boolean, val storm: Boolean,
    val cloudCount: Int, val cloudTint: Float, val cloudAlpha: Float,
    val drops: Int, val drizzle: Boolean, val flakes: Int,
) {
    val rnd = Random(7)
    val starX = FloatArray(90) { rnd.nextFloat() }
    val starY = FloatArray(90) { rnd.nextFloat() * 0.6f }
    val starR = FloatArray(90) { 0.6f + rnd.nextFloat() * 1.3f }
    val starP = FloatArray(90) { rnd.nextFloat() * 6.28f }
    val starS = FloatArray(90) { 0.6f + rnd.nextFloat() * 1.8f }

    // Clouds: layer 0 (far, small, slow) … 2 (near, big, fast).
    val cloudX = FloatArray(cloudCount) { rnd.nextFloat() }
    val cloudY = FloatArray(cloudCount) { 0.02f + rnd.nextFloat() * 0.34f }
    val cloudLayer = IntArray(cloudCount) { it % 3 }
    val cloudW = FloatArray(cloudCount) { 0.8f + rnd.nextFloat() * 0.6f }

    val dropX = FloatArray(drops) { rnd.nextFloat() }
    val dropY = FloatArray(drops) { rnd.nextFloat() }
    val dropV = FloatArray(drops) { 0.75f + rnd.nextFloat() * 0.5f }
    val dropL = FloatArray(drops) { 0.6f + rnd.nextFloat() * 0.6f }
    val dropA = FloatArray(drops) { 0.25f + rnd.nextFloat() * 0.35f }

    val flakeX = FloatArray(flakes) { rnd.nextFloat() }
    val flakeY = FloatArray(flakes) { rnd.nextFloat() }
    val flakeR = FloatArray(flakes) { 1.2f + rnd.nextFloat() * 2.8f }
    val flakeV = FloatArray(flakes) { 0.6f + rnd.nextFloat() * 0.8f }
    val flakeP = FloatArray(flakes) { rnd.nextFloat() * 6.28f }

    companion object {
        fun build(sky: Sky, intensity: Float): Scene = when (sky) {
            Sky.CLEAR -> Scene(true, true, false, false, 1, 0f, 0.35f, 0, false, 0)
            Sky.PARTLY -> Scene(true, true, false, false, 5, 0f, 0.85f, 0, false, 0)
            Sky.CLOUDY -> Scene(false, false, false, false, 9, 0.25f, 0.85f, 0, false, 0)
            Sky.FOG -> Scene(false, false, true, false, 4, 0.2f, 0.45f, 0, false, 0)
            Sky.DRIZZLE -> Scene(false, false, false, false, 8, 0.4f, 0.8f, (50 + 50 * intensity).toInt(), true, 0)
            Sky.RAIN -> Scene(false, false, false, false, 9, 0.55f, 0.85f, (90 + 150 * intensity).toInt(), false, 0)
            Sky.SNOW -> Scene(false, false, false, false, 7, 0.15f, 0.8f, 0, false, (50 + 110 * intensity).toInt())
            Sky.STORM -> Scene(false, false, false, true, 10, 0.75f, 0.9f, 220, false, 0)
        }
    }
}

/** A unit cloud (width 1, height ~0.6): overlapping puffs as one path, so alpha doesn't stack. */
private val CloudPath: Path = Path().apply {
    fun puff(cx: Float, cy: Float, r: Float) = addOval(Rect(cx - r, cy - r, cx + r, cy + r))
    puff(0.22f, 0.40f, 0.18f)
    puff(0.42f, 0.28f, 0.25f)
    puff(0.64f, 0.33f, 0.21f)
    puff(0.82f, 0.43f, 0.15f)
    addRoundRect(androidx.compose.ui.geometry.RoundRect(0.08f, 0.36f, 0.94f, 0.58f, 0.11f, 0.11f))
}

private fun DrawScope.drawStars(s: Scene, t: Float, night: Float) {
    val d = density
    for (i in s.starX.indices) {
        val tw = 0.55f + 0.45f * sin(t * s.starS[i] + s.starP[i])
        drawCircle(Color.White.copy(alpha = (tw * night).coerceIn(0f, 1f)), s.starR[i] * d,
            Offset(s.starX[i] * size.width, s.starY[i] * size.height))
    }
}

private fun DrawScope.moonCenter() = Offset(size.width * 0.8f, size.height * 0.11f)

/** On an arc: low on the left at sunrise, highest at midday, low on the right at sunset. */
private fun DrawScope.sunCenter(progress: Float) = Offset(
    size.width * (0.12f + 0.76f * progress),
    size.height * (0.26f - 0.18f * sin(PI.toFloat() * progress)),
)

private fun DrawScope.drawSun(t: Float, strength: Float, small: Boolean, progress: Float) {
    val d = density
    val c = sunCenter(progress)
    val r = (if (small) 26f else 32f) * d
    val pulse = 1f + 0.04f * sin(t * 0.8f)
    drawCircle(
        Brush.radialGradient(listOf(Color(0x66FFE59A), Color(0x00FFE59A)), c, r * 5f * pulse),
        r * 5f * pulse, c, alpha = strength,
    )
    rotate(t * 6f, c) {
        for (k in 0 until 12) {
            val a = k * 30f * (PI / 180f).toFloat()
            val dir = Offset(kotlin.math.cos(a), kotlin.math.sin(a))
            val len = if (k % 2 == 0) 16f else 10f
            drawLine(
                Color(0xCCFFE082).copy(alpha = 0.8f * strength),
                c + dir * (r + 8 * d), c + dir * (r + (8 + len) * d),
                strokeWidth = 3f * d, cap = StrokeCap.Round,
            )
        }
    }
    drawCircle(Brush.radialGradient(listOf(Color(0xFFFFF3C4), Color(0xFFFFD54F)), c, r), r, c, alpha = strength)
}

private fun DrawScope.drawMoon(night: Float) {
    val d = density
    val c = moonCenter()
    val r = 24f * d
    drawCircle(Brush.radialGradient(listOf(Color(0x40DDE6FF), Color(0x00DDE6FF)), c, r * 4), r * 4, c, alpha = night)
    drawCircle(Color(0xFFEDEFF6), r, c, alpha = night)
    // A few soft maria.
    drawCircle(Color(0x1A5A6480), r * 0.28f, c + Offset(-r * 0.3f, -r * 0.2f), alpha = night)
    drawCircle(Color(0x145A6480), r * 0.2f, c + Offset(r * 0.35f, r * 0.25f), alpha = night)
    drawCircle(Color(0x105A6480), r * 0.15f, c + Offset(-r * 0.05f, r * 0.45f), alpha = night)
}

private fun DrawScope.drawClouds(s: Scene, t: Float, night: Float, wind: Float) {
    if (s.cloudCount == 0) return
    val d = density
    val speedBase = (4f + wind * 0.35f).coerceAtMost(30f) * d // px/s for the far layer
    // Day white → grey for rain; night tones darker.
    val dayColor = androidx.compose.ui.graphics.lerp(Color(0xFFF7F9FC), Color(0xFF8592A3), s.cloudTint)
    val nightColor = androidx.compose.ui.graphics.lerp(Color(0xFF4A5468), Color(0xFF2A303C), s.cloudTint)
    val color = androidx.compose.ui.graphics.lerp(dayColor, nightColor, night)
    for (layer in 0..2) {
        val scaleW = size.width * (0.42f + layer * 0.2f)
        val speed = speedBase * (1f + layer * 0.9f)
        val alpha = s.cloudAlpha * (0.55f + layer * 0.2f)
        for (i in 0 until s.cloudCount) {
            if (s.cloudLayer[i] != layer) continue
            val w = scaleW * s.cloudW[i]
            val span = size.width + w
            val x = ((s.cloudX[i] * span + t * speed) % span) - w
            val y = s.cloudY[i] * size.height + layer * 18 * d
            translate(x, y) {
                scale(w, w, pivot = Offset.Zero) {
                    drawPath(CloudPath, color, alpha = alpha.coerceIn(0f, 1f))
                }
            }
        }
    }
}

private fun DrawScope.drawFog(t: Float) {
    val h = size.height
    for (k in 0 until 4) {
        val y = h * (0.3f + k * 0.17f)
        val dx = sin(t * 0.07f + k * 1.7f) * size.width * 0.15f
        drawRect(
            Brush.verticalGradient(listOf(Color(0x00FFFFFF), Color(0x38FFFFFF), Color(0x00FFFFFF)), y, y + h * 0.16f),
            topLeft = Offset(-size.width * 0.2f + dx, y),
            size = Size(size.width * 1.4f, h * 0.16f),
        )
    }
}

private fun DrawScope.drawRain(s: Scene, t: Float, wind: Float, night: Float) {
    val d = density
    val h = size.height
    val w = size.width
    val baseV = (if (s.drizzle) 520f else 1100f) * d
    val baseL = (if (s.drizzle) 9f else 20f) * d
    val slant = (wind / 60f).coerceIn(0.05f, 0.5f) // horizontal px per vertical px
    val color = if (night > 0.5f) Color(0xFFB8C7E0) else Color.White
    for (i in 0 until s.drops) {
        val len = baseL * s.dropL[i]
        val span = h + len
        val y = ((s.dropY[i] * span + t * baseV * s.dropV[i]) % span) - len
        val x = ((s.dropX[i] * w + y * slant) % w + w) % w
        drawLine(
            color.copy(alpha = s.dropA[i]),
            Offset(x, y), Offset(x + len * slant, y + len),
            strokeWidth = (if (s.drizzle) 1f else 1.4f) * d, cap = StrokeCap.Round,
        )
    }
}

private fun DrawScope.drawSnow(s: Scene, t: Float) {
    val d = density
    val h = size.height
    val w = size.width
    for (i in 0 until s.flakes) {
        val r = s.flakeR[i] * d
        val span = h + 2 * r
        val y = ((s.flakeY[i] * span + t * 55f * d * s.flakeV[i]) % span) - r
        val x = s.flakeX[i] * w + sin(t * (0.6f + s.flakeV[i] * 0.5f) + s.flakeP[i]) * 14f * d
        drawCircle(Color.White.copy(alpha = 0.55f + 0.4f * (s.flakeR[i] / 4f)), r, Offset(x, y))
    }
}

/** Double flash every ~7 s, with a bolt whose shape changes each time. */
private fun lightningEnvelope(t: Float): Float {
    val period = 7f
    val p = (t / period) - floor(t / period)
    return when {
        p < 0.035f -> 1f - p / 0.035f
        p in 0.08f..0.13f -> 0.7f * (1f - (p - 0.08f) / 0.05f)
        else -> 0f
    }
}

/** The bolt (and, when [flash], a full-screen flash for the plain renderer). */
private fun DrawScope.drawLightning(t: Float, flash: Boolean) {
    val cycle = floor(t / 7f).toInt()
    val env = lightningEnvelope(t)
    if (env <= 0f) return
    if (flash) drawRect(Color.White.copy(alpha = 0.32f * env))
    val r = Random(cycle)
    val path = Path()
    var x = size.width * (0.2f + r.nextFloat() * 0.6f)
    var y = size.height * 0.05f
    path.moveTo(x, y)
    while (y < size.height * 0.45f) {
        x += (r.nextFloat() - 0.5f) * 60f * density
        y += (18f + r.nextFloat() * 26f) * density
        path.lineTo(x, y)
    }
    drawPath(path, Color.White.copy(alpha = env), style = androidx.compose.ui.graphics.drawscope.Stroke(
        width = 2.5f * density, cap = StrokeCap.Round, join = androidx.compose.ui.graphics.StrokeJoin.Round))
}
