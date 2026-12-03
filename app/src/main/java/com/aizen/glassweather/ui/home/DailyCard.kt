package com.aizen.glassweather.ui.home

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.aizen.glassweather.R
import com.aizen.glassweather.data.Forecast
import com.aizen.glassweather.data.Units
import com.aizen.glassweather.ui.LocalNav
import com.aizen.glassweather.ui.Screen
import com.aizen.glassweather.ui.dayKey
import com.aizen.glassweather.ui.shared
import com.aizen.glassweather.ui.components.Format
import com.aizen.glassweather.ui.components.GlassCard
import com.aizen.glassweather.ui.components.TempColors
import com.aizen.glassweather.ui.components.WeatherIcon
import com.aizen.glassweather.ui.theme.LocalReduceMotion
import com.aizen.glassweather.ui.theme.RainBlue
import com.aizen.glassweather.ui.theme.TextDim
import com.aizen.glassweather.ui.theme.TextFaint
import java.time.LocalDate
import kotlinx.coroutines.delay

/**
 * 5- or 16-day list: each day's range as a bar on the period's common scale (coloured by
 * temperature, growing in one after the other), today's current temperature as a dot.
 * Tapping a day opens its detail screen; the icon, name and bar fly into its header.
 */
@Composable
fun DailyCard(f: Forecast, units: Units, placeId: String, modifier: Modifier = Modifier, days: Int = 16) {
    val count = days
    val days = upcoming(f, count)
    if (days.isEmpty()) return
    val gMin = days.minOf { it.min }
    val gMax = days.maxOf { it.max }
    val today = LocalDate.now(f.zone)
    val context = LocalContext.current
    val nav = LocalNav.current
    GlassCard(modifier, title = if (count <= 5) stringResource(R.string.daily5_title) else stringResource(R.string.daily_title)) {
        days.forEachIndexed { i, d ->
            val date = d.date.toString()
            Row(
                Modifier.fillMaxWidth().height(48.dp).clickable { nav.open(Screen.Day(placeId, date, count)) },
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(Format.dayLabel(context, d.date, today), style = MaterialTheme.typography.bodyLarge,
                    color = Color.White, maxLines = 1,
                    modifier = Modifier.width(92.dp).wrapContentWidth(Alignment.Start).shared(dayKey(placeId, date, count, "name"), bounds = true))
                WeatherIcon(d.code, true, 28.dp, Modifier.shared(dayKey(placeId, date, count, "icon")))
                Box(Modifier.width(44.dp), contentAlignment = Alignment.Center) {
                    if (d.rainChance >= 20) Text("${d.rainChance}%", style = MaterialTheme.typography.labelMedium, color = RainBlue)
                }
                Text(units.temp(d.min), color = TextDim, style = MaterialTheme.typography.bodyLarge,
                    textAlign = TextAlign.End, modifier = Modifier.width(38.dp))
                RangeBar(
                    d.min, d.max, gMin, gMax, index = i,
                    current = if (d.date == today) f.current.temperature else null,
                    modifier = Modifier.weight(1f).padding(horizontal = 10.dp).height(6.dp)
                        .shared(dayKey(placeId, date, count, "bar")),
                )
                Text(units.temp(d.max), color = Color.White, style = MaterialTheme.typography.bodyLarge,
                    modifier = Modifier.width(34.dp))
                Text("›", color = TextFaint, style = MaterialTheme.typography.titleMedium)
            }
            if (i < days.lastIndex) HorizontalDivider(color = Color(0x1AFFFFFF))
        }
    }
}

/** Days shown by a [count]-day card: from today, with a temperature range. */
internal fun upcoming(f: Forecast, count: Int): List<Forecast.Day> =
    f.daily.filter { !it.min.isNaN() && !it.max.isNaN() && !it.date.isBefore(LocalDate.now(f.zone)) }.take(count)

/** One day's min–max on the [gMin]..[gMax] scale; grows in after a stagger unless [animate] is off. */
@Composable
internal fun RangeBar(
    min: Double, max: Double, gMin: Double, gMax: Double, index: Int, current: Double?, modifier: Modifier,
    animate: Boolean = true,
) {
    val reduce = LocalReduceMotion.current || !animate
    val grow = remember { Animatable(if (reduce) 1f else 0f) }
    LaunchedEffect(min, max) {
        if (reduce) return@LaunchedEffect
        delay(120L + index * 45L)
        grow.animateTo(1f, tween(700, easing = FastOutSlowInEasing))
    }
    val range = (gMax - gMin).takeIf { it > 0 } ?: 1.0
    val stops = remember(gMin, gMax) { (0..6).map { TempColors.of(gMin + range * it / 6) } }
    Canvas(modifier) {
        val r = CornerRadius(size.height / 2)
        drawRoundRect(Color(0x26FFFFFF), cornerRadius = r)
        val a = ((min - gMin) / range).toFloat() * size.width
        val b = ((max - gMin) / range).toFloat() * size.width
        val end = a + (b - a).coerceAtLeast(size.height) * grow.value
        drawRoundRect(
            Brush.horizontalGradient(stops, 0f, size.width),
            topLeft = Offset(a, 0f), size = Size(end - a, size.height), cornerRadius = r,
        )
        if (current != null && grow.value > 0.95f) {
            val x = (((current - gMin) / range).toFloat() * size.width).coerceIn(a, b)
            drawCircle(Color(0xFF1C2230), size.height * 0.95f, Offset(x, size.height / 2))
            drawCircle(Color.White, size.height * 0.62f, Offset(x, size.height / 2))
        }
    }
}
