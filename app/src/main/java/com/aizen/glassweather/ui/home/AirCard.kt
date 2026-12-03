package com.aizen.glassweather.ui.home

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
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
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.aizen.glassweather.R
import com.aizen.glassweather.data.AirQuality
import com.aizen.glassweather.ui.components.GlassCard
import com.aizen.glassweather.ui.theme.LocalReduceMotion
import com.aizen.glassweather.ui.theme.TextDim
import kotlin.math.roundToInt

/** Colours of the six European AQI bands, good → extremely poor. */
internal val AqiColors = listOf(
    Color(0xFF50F0E6), Color(0xFF50CCAA), Color(0xFFF0E641), Color(0xFFFF5050), Color(0xFF960032), Color(0xFF7D2181),
)
private val PollenColors = listOf(Color(0x40FFFFFF), Color(0xFF7BE495), Color(0xFFFFD66B), Color(0xFFFF9F43), Color(0xFFFF5A5A))

/**
 * Air quality (European AQI with its band, a gauge, PM2.5/PM10/NO₂/O₃ in µg/m³) and, in Europe,
 * today's pollen by kind with a four-step level bar.
 */
@Composable
fun AirCard(air: AirQuality, modifier: Modifier = Modifier) {
    val aqi = air.aqi ?: return
    val level = AirQuality.level(aqi)
    val reduce = LocalReduceMotion.current
    val g = remember { Animatable(if (reduce) 1f else 0f) }
    LaunchedEffect(air.fetchedAt) { if (!reduce) { g.snapTo(0f); g.animateTo(1f, tween(1200, easing = FastOutSlowInEasing)) } }
    GlassCard(modifier, title = stringResource(R.string.air_title)) {
        Row(verticalAlignment = Alignment.Bottom) {
            Text("$aqi", style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Medium), color = Color.White)
            Spacer(Modifier.width(10.dp))
            Text(stringArrayResource(R.array.aqi_levels)[level], style = MaterialTheme.typography.titleMedium,
                color = AqiColors[level], modifier = Modifier.padding(bottom = 4.dp))
        }
        Spacer(Modifier.height(10.dp))
        Canvas(Modifier.fillMaxWidth().height(14.dp)) {
            val t = 5.dp.toPx()
            val y = size.height / 2
            drawLine(Brush.horizontalGradient(AqiColors), Offset(t / 2, y), Offset(size.width - t / 2, y), t, StrokeCap.Round)
            val x = t / 2 + (size.width - t) * (aqi / 120f).coerceIn(0f, 1f) * g.value
            drawCircle(Color(0x66000000), t * 1.2f, Offset(x, y))
            drawCircle(Color.White, t * 0.95f, Offset(x, y))
        }
        Spacer(Modifier.height(12.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            listOf("PM2.5" to air.pm25, "PM10" to air.pm10, "NO₂" to air.no2, "O₃" to air.ozone).forEach { (k, v) ->
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(v?.roundToInt()?.toString() ?: "--", style = MaterialTheme.typography.titleMedium, color = Color.White)
                    Text(k, style = MaterialTheme.typography.labelSmall, color = TextDim)
                }
            }
        }
        Text("µg/m³", style = MaterialTheme.typography.labelSmall, color = TextDim,
            modifier = Modifier.align(Alignment.End).padding(top = 2.dp))

        HorizontalDivider(Modifier.padding(vertical = 12.dp), color = Color(0x1AFFFFFF))
        Text(stringResource(R.string.pollen_title).uppercase(), style = MaterialTheme.typography.labelMedium, color = TextDim)
        Spacer(Modifier.height(8.dp))
        if (air.pollen.isEmpty()) {
            Text(stringResource(R.string.pollen_none), style = MaterialTheme.typography.bodySmall, color = TextDim)
        } else {
            val names = stringArrayResource(R.array.pollen_names)
            val levels = stringArrayResource(R.array.pollen_levels)
            air.pollen.entries.sortedByDescending { it.value }.forEach { (kind, v) ->
                val l = AirQuality.pollenLevel(kind, v)
                Row(Modifier.fillMaxWidth().height(30.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(names[kind.ordinal], style = MaterialTheme.typography.bodyMedium, color = Color.White, modifier = Modifier.weight(1f))
                    Text(levels[l], style = MaterialTheme.typography.bodySmall, color = TextDim, modifier = Modifier.padding(end = 10.dp))
                    Canvas(Modifier.width(76.dp).height(6.dp)) {
                        val seg = (size.width - 3 * 3.dp.toPx()) / 4
                        for (i in 0 until 4) {
                            drawRoundRect(
                                if (i < l) PollenColors[l] else Color(0x26FFFFFF),
                                Offset(i * (seg + 3.dp.toPx()), 0f), Size(seg, size.height), CornerRadius(size.height / 2),
                            )
                        }
                    }
                }
            }
        }
    }
}
