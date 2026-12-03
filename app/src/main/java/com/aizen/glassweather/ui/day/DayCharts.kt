package com.aizen.glassweather.ui.day

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aizen.glassweather.data.Forecast
import com.aizen.glassweather.ui.components.Charts
import com.aizen.glassweather.ui.theme.LocalReduceMotion
import com.aizen.glassweather.ui.theme.RainBlue
import kotlin.math.max

/** The four hour-by-hour views of a day. */
enum class Tab { TEMP, RAIN, WIND, UV }

/**
 * What one chart draws, already in display units. [labels] are the x-axis labels by column (null
 * = none), [tips] the scrub bubble's text by column, [now] the "now" position in columns (or null).
 */
class ChartData(
    val tab: Tab,
    val hours: List<Forecast.Hour>,
    val main: List<Double>,
    /** TEMP: feels-like; RAIN: mm; WIND: gusts. */
    val second: List<Double>,
    /** TEMP: °C, for the colour scale. */
    val celsius: List<Double>,
    val labels: List<String?>,
    val tips: List<String>,
    val now: Float?,
    /** Value labels by column (TEMP min/max), drawn on the curve. */
    val marks: Map<Int, String> = emptyMap(),
)

private val WindColor = Color(0xFF9AD8FF)

/**
 * One day's chart on 24 columns: night shaded, 0/6/12/18 h ticks, a "now" line on today. It draws
 * itself in (curves left to right, bars rising) whenever the tab or day changes, and a finger on it
 * shows the hour's values in a bubble.
 */
@Composable
fun DayChart(d: ChartData, key: Any, modifier: Modifier = Modifier) {
    val reduce = LocalReduceMotion.current
    val progress = remember(key) { Animatable(if (reduce) 1f else 0f) }
    LaunchedEffect(key) { if (!reduce) progress.animateTo(1f, tween(900, easing = FastOutSlowInEasing)) }
    val n = d.hours.size
    var sel by remember(key) { mutableStateOf<Int?>(null) }
    val measurer = rememberTextMeasurer()
    val axisStyle = TextStyle(color = Color(0x99FFFFFF), fontSize = 11.sp)
    val markStyle = TextStyle(color = Color.White, fontSize = 12.sp)
    val tipStyle = TextStyle(color = Color(0xFF1C2230), fontSize = 12.sp)

    Canvas(
        modifier
            .pointerInput(n) {
                fun col(x: Float) = (x / size.width * n).toInt().coerceIn(0, n - 1)
                detectTapGestures(onPress = { sel = col(it.x); tryAwaitRelease(); sel = null })
            }
            .pointerInput(n) {
                fun col(x: Float) = (x / size.width * n).toInt().coerceIn(0, n - 1)
                detectHorizontalDragGestures(
                    onDragStart = { sel = col(it.x) },
                    onDragEnd = { sel = null },
                    onDragCancel = { sel = null },
                    onHorizontalDrag = { c, _ -> c.consume(); sel = col(c.position.x) },
                )
            },
    ) {
        if (n == 0) return@Canvas
        val top = 34.dp.toPx() // room for the bubble and value marks
        val axis = 22.dp.toPx()
        val bottom = size.height - axis
        val colW = size.width / n
        fun x(i: Int) = colW * (i + 0.5f)

        // Night columns, then hour ticks.
        d.hours.forEachIndexed { i, h ->
            if (!h.isDay) drawRect(Color(0x1F000814), Offset(colW * i, 0f), Size(colW + 0.5f, bottom))
        }
        d.labels.forEachIndexed { i, l ->
            if (l == null) return@forEachIndexed
            drawLine(Color(0x1AFFFFFF), Offset(x(i), top - 6.dp.toPx()), Offset(x(i), bottom), 1.dp.toPx())
            val t = measurer.measure(l, axisStyle)
            drawText(t, topLeft = Offset((x(i) - t.size.width / 2f).coerceIn(0f, size.width - t.size.width), bottom + 5.dp.toPx()))
        }
        drawLine(Color(0x26FFFFFF), Offset(0f, bottom), Offset(size.width, bottom), 1.dp.toPx())

        val p = progress.value
        when (d.tab) {
            Tab.TEMP -> drawTemp(d, top, bottom, ::x, p, measurer, markStyle)
            Tab.RAIN -> drawRain(d, top, bottom, colW, ::x, p)
            Tab.WIND -> drawWind(d, top, bottom, ::x, p)
            Tab.UV -> drawUv(d, top, bottom, colW, ::x, p)
        }

        d.now?.let { c ->
            val nx = colW * c
            drawLine(Color.White, Offset(nx, top - 6.dp.toPx()), Offset(nx, bottom), 1.5.dp.toPx(),
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 6f)))
            drawCircle(Color.White, 3.5.dp.toPx(), Offset(nx, bottom))
        }

        sel?.let { i ->
            drawLine(Color(0xCCFFFFFF), Offset(x(i), top - 4.dp.toPx()), Offset(x(i), bottom), 1.dp.toPx())
            val t = measurer.measure(d.tips[i], tipStyle)
            val pad = 8.dp.toPx()
            val w = t.size.width + pad * 2
            val h = t.size.height + pad
            val left = (x(i) - w / 2).coerceIn(0f, size.width - w)
            drawRoundRect(Color(0xF2FFFFFF), Offset(left, 0f), Size(w, h), CornerRadius(h / 2))
            drawText(t, topLeft = Offset(left + pad, pad / 2))
        }
    }
}

private fun scale(values: List<Double>, extra: List<Double> = emptyList()): Pair<Double, Double> {
    val all = (values + extra).filter { !it.isNaN() }
    if (all.isEmpty()) return 0.0 to 1.0
    val lo = all.min()
    val hi = all.max()
    val pad = max((hi - lo) * 0.15, 1.0)
    return (lo - pad) to (hi + pad)
}

private fun DrawScope.drawTemp(
    d: ChartData, top: Float, bottom: Float, x: (Int) -> Float, p: Float,
    measurer: androidx.compose.ui.text.TextMeasurer, style: TextStyle,
) {
    val (lo, hi) = scale(d.main, d.second)
    fun y(v: Double) = bottom - ((v - lo) / (hi - lo)).toFloat() * (bottom - top - 10.dp.toPx()) - 6.dp.toPx()
    val pts = d.main.mapIndexed { i, v -> Offset(x(i), y(v)) }
    val feels = d.second.mapIndexed { i, v -> Offset(x(i), y(v)) }
    val line = Charts.smoothPath(pts)
    clipRect(right = size.width * p) {
        drawPath(Charts.fillUnder(line, pts, bottom), Brush.verticalGradient(listOf(Color(0x30FFFFFF), Color(0x00FFFFFF)), top, bottom))
        drawPath(Charts.smoothPath(feels), Color(0x8CFFFFFF),
            style = Stroke(1.5.dp.toPx(), cap = StrokeCap.Round, pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 8f))))
        drawPath(line, Charts.tempBrush(d.celsius, pts.first().x, pts.last().x), style = Stroke(3.dp.toPx(), cap = StrokeCap.Round))
    }
    if (p > 0.98f) d.marks.forEach { (i, label) ->
        val c = pts[i]
        drawCircle(Color.White, 3.5.dp.toPx(), c)
        val t = measurer.measure(label, style)
        drawText(t, topLeft = Offset((c.x - t.size.width / 2f).coerceIn(0f, size.width - t.size.width), c.y - t.size.height - 4.dp.toPx()))
    }
}

private fun DrawScope.drawRain(d: ChartData, top: Float, bottom: Float, colW: Float, x: (Int) -> Float, p: Float) {
    val h = bottom - top
    val mmMax = max(d.second.filter { !it.isNaN() }.maxOrNull() ?: 0.0, 2.0)
    val r = CornerRadius(3.dp.toPx())
    d.main.forEachIndexed { i, pct ->
        val bh = (pct / 100.0).toFloat() * h * p
        if (bh > 0) drawRoundRect(Color(0x407FC4FF), Offset(x(i) - colW * 0.38f, bottom - bh), Size(colW * 0.76f, bh), r)
        val mm = d.second[i]
        val mh = (mm / mmMax).toFloat() * h * p
        if (mm > 0.05) drawRoundRect(RainBlue, Offset(x(i) - colW * 0.18f, bottom - mh), Size(colW * 0.36f, max(mh, 2f)), r)
    }
}

private fun DrawScope.drawWind(d: ChartData, top: Float, bottom: Float, x: (Int) -> Float, p: Float) {
    val hi = max((d.second + d.main).filter { !it.isNaN() }.maxOrNull() ?: 0.0, 10.0) * 1.15
    val arrowRow = 16.dp.toPx()
    val base = bottom - arrowRow
    fun y(v: Double) = base - (if (v.isNaN()) 0f else (v / hi).toFloat()) * (base - top)
    val speed = d.main.mapIndexed { i, v -> Offset(x(i), y(v)) }
    val gusts = d.second.mapIndexed { i, v -> Offset(x(i), y(if (v.isNaN()) d.main[i] else v)) }
    val gustLine = Charts.smoothPath(gusts)
    val band = Path().apply {
        addPath(gustLine)
        speed.asReversed().forEach { lineTo(it.x, it.y) }
        close()
    }
    clipRect(right = size.width * p) {
        drawPath(band, Color(0x339AD8FF))
        drawPath(gustLine, Color(0x669AD8FF), style = Stroke(1.dp.toPx()))
        drawPath(Charts.smoothPath(speed), WindColor, style = Stroke(3.dp.toPx(), cap = StrokeCap.Round))
    }
    // Direction arrows every 3 h: they point where the wind blows TO.
    d.hours.forEachIndexed { i, h ->
        if (i % 3 != 1) return@forEachIndexed
        val c = Offset(x(i), bottom - arrowRow / 2)
        val s = 5.dp.toPx()
        rotate(h.windDir + 180f, c) {
            val a = Path().apply {
                moveTo(c.x, c.y - s); lineTo(c.x + s * 0.7f, c.y + s * 0.8f); lineTo(c.x, c.y + s * 0.35f); lineTo(c.x - s * 0.7f, c.y + s * 0.8f); close()
            }
            drawPath(a, Color(0xB3FFFFFF).copy(alpha = 0.7f * p))
        }
    }
}

private fun DrawScope.drawUv(d: ChartData, top: Float, bottom: Float, colW: Float, x: (Int) -> Float, p: Float) {
    val hi = max(d.main.maxOrNull() ?: 0.0, 11.0)
    val r = CornerRadius(4.dp.toPx())
    d.main.forEachIndexed { i, uv ->
        if (uv < 0.05) return@forEachIndexed
        val bh = (uv / hi).toFloat() * (bottom - top) * p
        drawRoundRect(Charts.UvColors[Charts.uvLevel(uv)], Offset(x(i) - colW * 0.32f, bottom - bh), Size(colW * 0.64f, bh), r)
    }
}
