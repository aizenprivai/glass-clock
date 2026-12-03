package com.aizen.glassweather.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathOperation
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.aizen.glassweather.data.Wmo
import com.aizen.glassweather.data.Wmo.Sky

private val Sun = Color(0xFFFFD54F)
private val SunRay = Color(0xFFFFC83D)
private val MoonC = Color(0xFFF2F0D8)
private val CloudLight = Color(0xFFF5F7FA)
private val CloudMid = Color(0xFFC9D2DD)
private val CloudDark = Color(0xFF98A3B3)
private val Drop = Color(0xFF6FB7FF)
private val Bolt = Color(0xFFFFC83D)

/**
 * Colour weather icon drawn in code (crisp at any size). [animated] adds gentle motion:
 * turning sun rays, falling drops/flakes, bobbing clouds — used for the big hero icon.
 */
@Composable
fun WeatherIcon(code: Int, isDay: Boolean, size: Dp, modifier: Modifier = Modifier, animated: Boolean = false) {
    val sky = Wmo.sky(code)
    val phase = if (animated) {
        val tr = rememberInfiniteTransition(label = "icon")
        val p by tr.animateFloat(0f, 1f, infiniteRepeatable(tween(2400, easing = LinearEasing), RepeatMode.Restart), label = "p")
        p
    } else 0f
    Canvas(modifier.size(size)) { drawWeather(sky, isDay, phase, animated) }
}

/** Draws in a square of side `size.minDimension`; [p] 0..1 animation phase. */
fun DrawScope.drawWeather(sky: Sky, isDay: Boolean, p: Float, animated: Boolean) {
    val s = size.minDimension
    val bob = if (animated) kotlin.math.sin(p * 2 * Math.PI).toFloat() * s * 0.015f else 0f
    when (sky) {
        Sky.CLEAR -> if (isDay) sun(Offset(s * .5f, s * .5f), s * .22f, p, animated) else moon(Offset(s * .5f, s * .5f), s * .28f)
        Sky.PARTLY -> {
            if (isDay) sun(Offset(s * .38f, s * .36f), s * .17f, p, animated) else moon(Offset(s * .38f, s * .34f), s * .2f)
            cloud(Offset(s * .55f, s * .64f + bob), s * .68f, CloudLight)
        }
        Sky.CLOUDY -> {
            cloud(Offset(s * .62f, s * .42f - bob), s * .55f, CloudMid)
            cloud(Offset(s * .44f, s * .6f + bob), s * .72f, CloudLight)
        }
        Sky.FOG -> {
            cloud(Offset(s * .5f, s * .42f), s * .7f, CloudMid)
            for (k in 0..2) {
                val y = s * (.66f + k * .1f)
                val off = if (animated) kotlin.math.sin((p + k * .3f) * 2 * Math.PI).toFloat() * s * .04f else 0f
                drawLine(Color(0xFFDDE3EA), Offset(s * .18f + off, y), Offset(s * .82f + off, y), s * .045f, StrokeCap.Round)
            }
        }
        Sky.DRIZZLE, Sky.RAIN, Sky.STORM -> {
            val dark = sky != Sky.DRIZZLE
            cloud(Offset(s * .5f, s * .42f + bob), s * .78f, if (sky == Sky.STORM) CloudDark else if (dark) CloudMid else CloudLight)
            if (sky == Sky.STORM) bolt(s)
            val n = if (sky == Sky.DRIZZLE) 2 else 3
            for (k in 0 until n) {
                val x0 = s * (if (n == 2) .38f + k * .24f else .3f + k * .2f)
                val fall = if (animated) ((p + k * .33f) % 1f) * s * .12f else 0f
                val a = if (animated) 1f - ((p + k * .33f) % 1f) * .6f else 1f
                val len = if (sky == Sky.DRIZZLE) s * .07f else s * .12f
                val y0 = s * .7f + fall
                drawLine(Drop.copy(alpha = a), Offset(x0, y0), Offset(x0 - len * .35f, y0 + len), s * .05f, StrokeCap.Round)
            }
        }
        Sky.SNOW -> {
            cloud(Offset(s * .5f, s * .42f + bob), s * .78f, CloudLight)
            for (k in 0..2) {
                val x = s * (.32f + k * .18f)
                val fall = if (animated) ((p + k * .33f) % 1f) * s * .1f else 0f
                flake(Offset(x, s * (if (k == 1) .8f else .74f) + fall), s * .055f)
            }
        }
    }
}

private fun DrawScope.sun(c: Offset, r: Float, p: Float, animated: Boolean) {
    rotate(if (animated) p * 45f else 0f, c) {
        for (k in 0 until 8) {
            val a = Math.toRadians(k * 45.0)
            val dir = Offset(kotlin.math.cos(a).toFloat(), kotlin.math.sin(a).toFloat())
            drawLine(SunRay, c + dir * (r * 1.35f), c + dir * (r * 1.8f), r * .28f, StrokeCap.Round)
        }
    }
    drawCircle(Sun, r, c)
}

private fun DrawScope.moon(c: Offset, r: Float) {
    val disc = Path().apply { addOval(Rect(c, r)) }
    val bite = Path().apply { addOval(Rect(c + Offset(r * .55f, -r * .35f), r * .9f)) }
    drawPath(Path.combine(PathOperation.Difference, disc, bite), MoonC)
}

/** Cloud centred at [c] with width [w]. */
private fun DrawScope.cloud(c: Offset, w: Float, color: Color) {
    val h = w * .6f
    val l = c.x - w / 2
    val t = c.y - h / 2
    val p = Path().apply {
        addOval(Rect(Offset(l + w * .3f, t + h * .55f), w * .2f))
        addOval(Rect(Offset(l + w * .52f, t + h * .4f), w * .26f))
        addOval(Rect(Offset(l + w * .74f, t + h * .6f), w * .18f))
        addRoundRect(RoundRect(l + w * .1f, t + h * .55f, l + w * .92f, t + h * .95f, w * .2f, w * .2f))
    }
    drawPath(p, color)
}

private fun DrawScope.bolt(s: Float) {
    val p = Path().apply {
        moveTo(s * .55f, s * .5f); lineTo(s * .4f, s * .74f); lineTo(s * .52f, s * .74f)
        lineTo(s * .44f, s * .95f); lineTo(s * .66f, s * .66f); lineTo(s * .54f, s * .66f); lineTo(s * .62f, s * .5f)
        close()
    }
    drawPath(p, Bolt)
}

private fun DrawScope.flake(c: Offset, r: Float) {
    for (k in 0 until 3) {
        val a = Math.toRadians(k * 60.0)
        val d = Offset(kotlin.math.cos(a).toFloat(), kotlin.math.sin(a).toFloat()) * r
        drawLine(Color.White, c - d, c + d, r * .35f, StrokeCap.Round)
    }
}
