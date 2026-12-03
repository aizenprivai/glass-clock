package com.aizen.glassweather.ui.home

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aizen.glassweather.R
import com.aizen.glassweather.data.Forecast
import com.aizen.glassweather.data.Units
import com.aizen.glassweather.ui.components.GlassCard
import com.aizen.glassweather.ui.components.TempColors
import com.aizen.glassweather.ui.components.WeatherIcon
import com.aizen.glassweather.ui.theme.Inter
import com.aizen.glassweather.ui.theme.LocalReduceMotion
import com.aizen.glassweather.ui.theme.RainBlue
import com.aizen.glassweather.ui.theme.TextDim

private val ColW = 58.dp

/**
 * Next 48 hours, scrollable: time, icon, rain chance, and a temperature curve (coloured by
 * temperature) that draws itself from left to right when the forecast arrives.
 */
@Composable
fun HourlyCard(f: Forecast, units: Units, system24h: Boolean, modifier: Modifier = Modifier) {
    val hours = remember(f) { f.upcomingHours().take(48) }
    if (hours.isEmpty()) return
    val fmt = remember(units, system24h) { units.hourFormatter(system24h) }
    val now = stringResource(R.string.now)
    val reduce = LocalReduceMotion.current
    val progress = remember { Animatable(if (reduce) 1f else 0f) }
    LaunchedEffect(f.fetchedAt) {
        if (reduce) return@LaunchedEffect
        progress.snapTo(0f)
        progress.animateTo(1f, tween(1500, easing = FastOutSlowInEasing))
    }
    GlassCard(modifier, title = stringResource(R.string.hourly_title)) {
        Column(Modifier.horizontalScroll(rememberScrollState())) {
            Row {
                hours.forEachIndexed { i, h ->
                    Column(Modifier.width(ColW), horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            if (i == 0) now else Units.at(h.time, f.zone).format(fmt),
                            style = MaterialTheme.typography.labelMedium,
                            color = if (i == 0) Color.White else TextDim,
                        )
                        Spacer(Modifier.height(6.dp))
                        WeatherIcon(h.code, h.isDay, 30.dp)
                        Text(
                            if (h.rainChance >= 10) "${h.rainChance}%" else "",
                            style = MaterialTheme.typography.labelSmall, color = RainBlue,
                            modifier = Modifier.height(16.dp),
                        )
                    }
                }
            }
            TempCurve(hours.map { units.tempValue(it.temperature) }, hours.map { it.temperature }, { progress.value },
                Modifier.width(ColW * hours.size).height(76.dp))
        }
    }
}

/** Smooth curve through the hourly temperatures, with labels; [progress] reveals it. */
@Composable
private fun TempCurve(values: List<Double>, celsius: List<Double>, progress: () -> Float, modifier: Modifier) {
    val measurer = rememberTextMeasurer()
    val style = TextStyle(fontFamily = Inter, fontWeight = FontWeight.SemiBold, fontSize = 13.sp, color = Color.White)
    val colors = remember(celsius) { celsius.map { TempColors.of(it) } }
    Canvas(modifier) {
        val col = ColW.toPx()
        val top = 24.dp.toPx()
        val bottom = 10.dp.toPx()
        val min = values.min()
        val max = values.max()
        val range = (max - min).takeIf { it > 0.5 } ?: 1.0
        val pts = values.mapIndexed { i, v ->
            Offset(col * (i + 0.5f), (top + (1 - (v - min) / range) * (size.height - top - bottom)).toFloat())
        }
        val line = Path().apply {
            moveTo(pts[0].x, pts[0].y)
            for (i in 1 until pts.size) {
                val a = pts[i - 1]
                val b = pts[i]
                val mx = (a.x + b.x) / 2
                cubicTo(mx, a.y, mx, b.y, b.x, b.y)
            }
        }
        val fill = Path().apply {
            addPath(line)
            lineTo(pts.last().x, size.height)
            lineTo(pts.first().x, size.height)
            close()
        }
        clipRect(right = size.width * progress()) {
            drawPath(fill, Brush.verticalGradient(listOf(Color(0x33FFFFFF), Color(0x00FFFFFF)), top, size.height))
            drawPath(
                line,
                if (colors.size > 1) Brush.horizontalGradient(colors, pts.first().x, pts.last().x) else Brush.linearGradient(listOf(colors[0], colors[0])),
                style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round),
            )
            pts.forEachIndexed { i, p ->
                drawCircle(Color.White, 3.dp.toPx(), p)
                val label = measurer.measure("${Math.round(values[i])}°", style)
                drawText(label, topLeft = Offset(p.x - label.size.width / 2f, p.y - label.size.height - 6.dp.toPx()))
            }
        }
    }
}
