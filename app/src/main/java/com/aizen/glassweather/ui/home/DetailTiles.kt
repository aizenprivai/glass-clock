package com.aizen.glassweather.ui.home

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aizen.glassweather.R
import com.aizen.glassweather.data.Forecast
import com.aizen.glassweather.data.Moon
import com.aizen.glassweather.data.Units
import com.aizen.glassweather.ui.components.GlassCard
import com.aizen.glassweather.ui.theme.Amber
import com.aizen.glassweather.ui.theme.LocalReduceMotion
import com.aizen.glassweather.ui.theme.RainBlue
import com.aizen.glassweather.ui.theme.TextDim
import java.time.Instant
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

private val Gap = 14.dp

/** Two-column grid of square detail tiles: UV, wind, humidity, pressure, visibility, feels like, rain, sun, moon. */
@Composable
fun DetailTiles(f: Forecast, units: Units, system24h: Boolean, modifier: Modifier = Modifier) {
    val tiles: List<@Composable (Modifier) -> Unit> = listOf(
        { m -> UvTile(f, m) },
        { m -> WindTile(f, units, m) },
        { m -> HumidityTile(f, units, m) },
        { m -> PressureTile(f, units, m) },
        { m -> SunTile(f, units, system24h, m) },
        { m -> MoonTile(m) },
        { m -> FeelsTile(f, units, m) },
        { m -> PrecipTile(f, units, m) },
        { m -> VisibilityTile(f, units, m) },
    )
    Column(modifier, verticalArrangement = Arrangement.spacedBy(Gap)) {
        tiles.chunked(2).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(Gap)) {
                row.forEach { it(Modifier.weight(1f).aspectRatio(1f)) }
                if (row.size == 1) Spacer(Modifier.weight(1f))
            }
        }
    }
}

/** 0 → 1 once, when the tile first shows (instantly with reduced motion). */
@Composable
private fun grow(key: Any?, duration: Int = 1100): Float {
    val reduce = LocalReduceMotion.current
    val a = remember { Animatable(if (reduce) 1f else 0f) }
    LaunchedEffect(key) {
        if (reduce) a.snapTo(1f) else { a.snapTo(0f); a.animateTo(1f, tween(duration, easing = FastOutSlowInEasing)) }
    }
    return a.value
}

/** Angle that swings in with a spring, from [from] to [to] degrees. */
@Composable
private fun needle(to: Float, from: Float): Float {
    val reduce = LocalReduceMotion.current
    val a = remember { Animatable(if (reduce) to else from) }
    LaunchedEffect(to) {
        if (reduce) a.snapTo(to) else a.animateTo(to, spring(dampingRatio = 0.45f, stiffness = Spring.StiffnessVeryLow))
    }
    return a.value
}

@Composable
private fun Tile(title: String, modifier: Modifier, content: @Composable ColumnScope.() -> Unit) {
    GlassCard(modifier, title = title, content = content)
}

@Composable
private fun Big(text: String) {
    Text(text, style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Medium), color = Color.White, maxLines = 1)
}

@Composable
private fun Small(text: String, color: Color = TextDim) {
    Text(text, style = MaterialTheme.typography.bodySmall, color = color, maxLines = 2)
}

/** A thin rounded bar with a gradient track and a dot at [pos] (0..1). */
private fun DrawScope.scaleBar(colors: List<Color>, pos: Float) {
    val h = 5.dp.toPx()
    val y = size.height / 2
    drawLine(Brush.horizontalGradient(colors), Offset(h / 2, y), Offset(size.width - h / 2, y), h, StrokeCap.Round)
    val x = h / 2 + (size.width - h) * pos.coerceIn(0f, 1f)
    drawCircle(Color(0x66000000), h * 1.2f, Offset(x, y))
    drawCircle(Color.White, h * 0.95f, Offset(x, y))
}

@Composable
private fun UvTile(f: Forecast, modifier: Modifier) {
    val uv = f.current.uv.takeUnless { it.isNaN() } ?: 0.0
    val level = when { uv < 3 -> 0; uv < 6 -> 1; uv < 8 -> 2; uv < 11 -> 3; else -> 4 }
    val g = grow(f.fetchedAt)
    Tile(stringResource(R.string.tile_uv), modifier) {
        Big(uv.roundToInt().toString())
        Text(stringArrayResource(R.array.uv_levels)[level], style = MaterialTheme.typography.titleSmall, color = Color.White)
        Spacer(Modifier.weight(1f))
        Canvas(Modifier.fillMaxWidth().height(14.dp)) {
            scaleBar(listOf(Color(0xFF6BD66B), Color(0xFFFFE15A), Color(0xFFFF9F43), Color(0xFFFF5A5A), Color(0xFFB57BFF)), (uv / 11.0).toFloat() * g)
        }
        f.today()?.uvMax?.takeUnless { it.isNaN() }?.let {
            Spacer(Modifier.height(6.dp))
            Small(stringResource(R.string.uv_peak, it.roundToInt().toString()))
        }
    }
}

@Composable
private fun WindTile(f: Forecast, units: Units, modifier: Modifier) {
    val french = LocalContext.current.resources.configuration.locales[0].language == "fr"
    val dir = f.current.windDir
    // The arrow points where the wind blows TO.
    val angle = needle((dir + 180).toFloat(), (dir + 180 - 120).toFloat())
    val measurer = rememberTextMeasurer()
    val labels = if (french) listOf("N", "E", "S", "O") else listOf("N", "E", "S", "W")
    Tile(stringResource(R.string.tile_wind), modifier) {
        Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
            Canvas(Modifier.fillMaxSize()) {
                val r = size.minDimension / 2 - 2.dp.toPx()
                val c = center
                for (k in 0 until 72) {
                    val a = k * 5f * (PI / 180f).toFloat()
                    val major = k % 18 == 0
                    val inner = r - (if (major) 7.dp else 4.dp).toPx()
                    drawLine(if (major) Color.White else Color(0x55FFFFFF),
                        c + Offset(sin(a), -cos(a)) * inner, c + Offset(sin(a), -cos(a)) * r,
                        if (major) 1.6.dp.toPx() else 1.dp.toPx())
                }
                labels.forEachIndexed { i, s ->
                    val a = i * PI.toFloat() / 2
                    val m = measurer.measure(s, TextStyle(color = TextDim, fontSize = 9.sp, fontWeight = FontWeight.SemiBold))
                    val p = c + Offset(sin(a), -cos(a)) * (r - 15.dp.toPx())
                    drawText(m, topLeft = p - Offset(m.size.width / 2f, m.size.height / 2f))
                }
                rotate(angle, c) {
                    val len = r - 4.dp.toPx()
                    val head = Path().apply {
                        moveTo(c.x, c.y - len)
                        lineTo(c.x - 5.dp.toPx(), c.y - len + 10.dp.toPx())
                        lineTo(c.x + 5.dp.toPx(), c.y - len + 10.dp.toPx())
                        close()
                    }
                    drawLine(Amber, Offset(c.x, c.y + len - 6.dp.toPx()), Offset(c.x, c.y - len + 8.dp.toPx()), 2.dp.toPx(), StrokeCap.Round)
                    drawPath(head, Amber)
                    drawCircle(Amber, 3.dp.toPx(), Offset(c.x, c.y + len - 6.dp.toPx()))
                }
                drawCircle(Color(0xCC1A2230), r * 0.42f, c)
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text("${units.windValue(f.current.windSpeed).roundToInt()}", style = MaterialTheme.typography.titleLarge, color = Color.White)
                Text(units.windUnit(), style = MaterialTheme.typography.labelSmall, color = TextDim)
            }
        }
        Spacer(Modifier.height(6.dp))
        Small(Units.compass(dir, french) + " · " + stringResource(R.string.wind_gusts, units.wind(f.current.windGusts)))
    }
}

@Composable
private fun HumidityTile(f: Forecast, units: Units, modifier: Modifier) {
    val h = f.current.humidity
    val g = grow(f.fetchedAt)
    Tile(stringResource(R.string.tile_humidity), modifier) {
        Big("$h %")
        Spacer(Modifier.weight(1f))
        Canvas(Modifier.fillMaxWidth().height(10.dp)) {
            val t = 6.dp.toPx()
            val y = size.height / 2
            drawLine(Color(0x33FFFFFF), Offset(t / 2, y), Offset(size.width - t / 2, y), t, StrokeCap.Round)
            val end = t / 2 + (size.width - t) * (h / 100f) * g
            drawLine(Brush.horizontalGradient(listOf(Color(0xFF9BD8FF), RainBlue, Color(0xFF3E8EF7))), Offset(t / 2, y), Offset(end, y), t, StrokeCap.Round)
        }
        Spacer(Modifier.height(8.dp))
        Small(stringResource(R.string.dew_point, units.temp(f.current.dewPoint)))
    }
}

@Composable
private fun PressureTile(f: Forecast, units: Units, modifier: Modifier) {
    val p = f.current.pressure
    val frac = (((if (p.isNaN()) 1013.0 else p) - 960.0) / 90.0).toFloat().coerceIn(0f, 1f)
    val sweep = 260f
    val start = 90f + (360f - sweep) / 2f
    val a = needle(start + sweep * frac, start)
    val trend = f.pressureTrend()
    val (arrow, label) = when {
        trend == null -> "" to ""
        trend > 1.0 -> "↗ " to stringResource(R.string.trend_rising)
        trend < -1.0 -> "↘ " to stringResource(R.string.trend_falling)
        else -> "→ " to stringResource(R.string.trend_steady)
    }
    Tile(stringResource(R.string.tile_pressure), modifier) {
        Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
            Canvas(Modifier.fillMaxSize()) {
                val st = 6.dp.toPx()
                val r = size.minDimension / 2 - st
                val rect = Rect(center - Offset(r, r), Size(2 * r, 2 * r))
                drawArc(Brush.sweepGradient(listOf(Color(0xFF7FC4FF), Color(0xFFFFFFFF), Color(0xFFFFC85A), Color(0xFF7FC4FF)), center),
                    start, sweep, false, rect.topLeft, rect.size, alpha = 0.35f, style = Stroke(st, cap = StrokeCap.Round))
                val rad = a * (PI / 180f).toFloat()
                val tip = center + Offset(cos(rad), sin(rad)) * r
                drawLine(Color.White, center + Offset(cos(rad), sin(rad)) * (r - 12.dp.toPx()), tip, 3.dp.toPx(), StrokeCap.Round)
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                val s = units.pressure(p).split(" ")
                Text(s.first(), style = MaterialTheme.typography.titleLarge, color = Color.White)
                if (s.size > 1) Text(s[1], style = MaterialTheme.typography.labelSmall, color = TextDim)
            }
        }
        if (label.isNotEmpty()) {
            Spacer(Modifier.height(6.dp))
            Small(arrow + label)
        }
    }
}

@Composable
private fun VisibilityTile(f: Forecast, units: Units, modifier: Modifier) {
    val m = f.current.visibility
    val level = when { m.isNaN() -> 3; m < 1000 -> 0; m < 4000 -> 1; m < 10000 -> 2; m < 20000 -> 3; else -> 4 }
    Tile(stringResource(R.string.tile_visibility), modifier) {
        Big(units.visibility(m))
        Spacer(Modifier.weight(1f))
        Small(stringArrayResource(R.array.vis_levels)[level], Color.White)
    }
}

@Composable
private fun FeelsTile(f: Forecast, units: Units, modifier: Modifier) {
    val d = f.current.apparent - f.current.temperature
    Tile(stringResource(R.string.tile_feels), modifier) {
        Big(units.temp(f.current.apparent))
        Spacer(Modifier.weight(1f))
        Small(stringResource(when { d < -1.5 -> R.string.feels_colder; d > 1.5 -> R.string.feels_warmer; else -> R.string.feels_same }), Color.White)
    }
}

@Composable
private fun PrecipTile(f: Forecast, units: Units, modifier: Modifier) {
    val past = remember(f) { f.past24hPrecip() }
    val next = remember(f) { f.upcomingHours().take(24).sumOf { if (it.precipitation.isNaN()) 0.0 else it.precipitation } }
    Tile(stringResource(R.string.tile_precip), modifier) {
        Big(units.precip(past))
        Small(stringResource(R.string.precip_past))
        Spacer(Modifier.weight(1f))
        Small(stringResource(R.string.precip_next, units.precip(next)), Color.White)
    }
}

@Composable
private fun SunTile(f: Forecast, units: Units, system24h: Boolean, modifier: Modifier) {
    val day = f.today() ?: return
    val fmt = remember(units, system24h) { units.timeFormatter(system24h) }
    val now = System.currentTimeMillis()
    val prog = if (day.sunset > day.sunrise) ((now - day.sunrise).toFloat() / (day.sunset - day.sunrise)) else 0.5f
    val g = grow(f.fetchedAt, 1600)
    val shown = prog.coerceIn(-0.08f, 1.08f) * g
    val hours = (day.daylight / 3600).toInt()
    val mins = ((day.daylight % 3600) / 60).toInt()
    Tile(stringResource(R.string.tile_sun), modifier) {
        Canvas(Modifier.weight(1f).fillMaxWidth()) {
            val w = size.width
            val base = size.height * 0.78f
            val top = size.height * 0.12f
            // Arc from sunrise (left) to sunset (right), as a dashed half-sine.
            val path = Path()
            for (i in 0..40) {
                val t = i / 40f
                val x = w * t
                val y = base - (base - top) * sin(PI.toFloat() * t)
                if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
            }
            drawPath(path, Color(0x66FFFFFF), style = Stroke(1.5.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 6f))))
            drawLine(Color(0x55FFFFFF), Offset(0f, base), Offset(w, base), 1.dp.toPx())
            val t = shown.coerceIn(0f, 1f)
            val p = Offset(w * t, base - (base - top) * sin(PI.toFloat() * t))
            val up = prog in 0f..1f
            if (up) {
                drawCircle(Brush.radialGradient(listOf(Color(0x88FFD36B), Color(0x00FFD36B)), p, 16.dp.toPx()), 16.dp.toPx(), p)
                drawCircle(Color(0xFFFFE08A), 6.dp.toPx(), p)
            } else {
                drawCircle(Color(0x88FFFFFF), 4.dp.toPx(), Offset(if (prog < 0) 0f else w, base))
            }
        }
        Small(stringResource(R.string.sunrise_at, fmt.format(Units.at(day.sunrise, f.zone))), Color.White)
        Small(stringResource(R.string.sunset_at, fmt.format(Units.at(day.sunset, f.zone))), Color.White)
        if (day.daylight > 0) Small(stringResource(R.string.daylight, hours, mins))
    }
}

@Composable
private fun MoonTile(modifier: Modifier) {
    val phase = remember { Moon.phase(Instant.now()) }
    val lit = (Moon.illumination(phase) * 100).roundToInt()
    val toFull = Moon.daysToFull(phase)
    Tile(stringResource(R.string.tile_moon), modifier) {
        Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
            Canvas(Modifier.size(64.dp)) { drawMoonPhase(phase) }
        }
        Small(stringArrayResource(R.array.moon_phases)[Moon.phaseIndex(phase)], Color.White)
        Small(stringResource(R.string.moon_lit, lit))
        Small(if (toFull < 1.0 || toFull > 28.5) stringResource(R.string.moon_full_soon) else stringResource(R.string.moon_full_in, toFull.roundToInt()))
    }
}

/** Moon disc lit for [phase] (0 new … 0.5 full … 1): waxing lit on the right, waning on the left. */
private fun DrawScope.drawMoonPhase(phase: Double) {
    val r = size.minDimension / 2
    val c = center
    drawCircle(Brush.radialGradient(listOf(Color(0x33DDE6FF), Color(0x00DDE6FF)), c, r * 1.5f), r * 1.5f, c)
    drawCircle(Color(0x2EFFFFFF), r, c)
    val k = cos(2 * PI * phase).toFloat() // 1 new … -1 full
    val ex = r * abs(k)
    val lit = Path().apply {
        moveTo(c.x, c.y - r)
        arcTo(Rect(c.x - r, c.y - r, c.x + r, c.y + r), -90f, 180f, false) // right half, top → bottom
        val ell = Rect(c.x - ex, c.y - r, c.x + ex, c.y + r)
        if (k > 0) arcTo(ell, 90f, -180f, false) else arcTo(ell, 90f, 180f, false)
        close()
    }
    val waning = phase > 0.5
    scale(if (waning) -1f else 1f, 1f, c) {
        drawPath(lit, Brush.radialGradient(listOf(Color(0xFFFDFDF7), Color(0xFFD9DCE6)), c, r))
    }
}

/** Rain over the next 3 hours: a sentence and 15-minute bars. Hidden when it stays dry. */
@Composable
fun NowcastCard(f: Forecast, modifier: Modifier = Modifier) {
    val slots = remember(f) { com.aizen.glassweather.data.Nowcast.slots(f) }
    val state = remember(slots) { com.aizen.glassweather.data.Nowcast.state(slots) }
    if (state == com.aizen.glassweather.data.Nowcast.State.Dry) return
    val g = grow(f.fetchedAt)
    val now = stringResource(R.string.now)
    val labels = listOf(now, stringResource(R.string.in_hours, 1), stringResource(R.string.in_hours, 2), stringResource(R.string.in_hours, 3))
    GlassCard(modifier, title = stringResource(R.string.nowcast_title)) {
        Text(
            when (state) {
                is com.aizen.glassweather.data.Nowcast.State.StartsIn ->
                    if (state.minutes < 5) stringResource(R.string.rain_now) else stringResource(R.string.rain_in, state.minutes)
                is com.aizen.glassweather.data.Nowcast.State.StopsIn -> stringResource(R.string.rain_stops, maxOf(5, state.minutes))
                else -> stringResource(R.string.rain_all)
            },
            style = MaterialTheme.typography.titleMedium, color = Color.White,
        )
        Spacer(Modifier.height(12.dp))
        val max = maxOf(1.0, slots.maxOfOrNull { it.mm } ?: 0.0)
        Canvas(Modifier.fillMaxWidth().height(64.dp)) {
            val n = 12
            val bw = size.width / n
            for (i in 0 until n) {
                val mm = slots.getOrNull(i)?.mm ?: 0.0
                val h = if (mm < 0.02) 2.dp.toPx() else (size.height * (mm / max).toFloat() * g).coerceAtLeast(3.dp.toPx())
                drawRoundRect(
                    if (mm >= com.aizen.glassweather.data.Nowcast.WET) RainBlue else Color(0x40FFFFFF),
                    Offset(i * bw + bw * 0.18f, size.height - h), Size(bw * 0.64f, h),
                    androidx.compose.ui.geometry.CornerRadius(3.dp.toPx()),
                )
            }
        }
        Spacer(Modifier.height(6.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            labels.forEach { Text(it, style = MaterialTheme.typography.labelSmall, color = TextDim) }
        }
    }
}
