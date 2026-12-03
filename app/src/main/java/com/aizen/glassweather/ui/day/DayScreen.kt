package com.aizen.glassweather.ui.day

import android.content.Context
import android.text.format.DateFormat
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.aizen.glassweather.R
import com.aizen.glassweather.data.Forecast
import com.aizen.glassweather.data.Moon
import com.aizen.glassweather.data.SettingsStore
import com.aizen.glassweather.data.Units
import com.aizen.glassweather.data.Wmo
import com.aizen.glassweather.ui.LocalNav
import com.aizen.glassweather.ui.Screen
import com.aizen.glassweather.ui.components.Charts
import com.aizen.glassweather.ui.components.Format
import com.aizen.glassweather.ui.components.GlassCard
import com.aizen.glassweather.ui.components.WeatherIcon
import com.aizen.glassweather.ui.components.glass
import com.aizen.glassweather.ui.dayKey
import com.aizen.glassweather.ui.home.HomeViewModel
import com.aizen.glassweather.ui.home.RangeBar
import com.aizen.glassweather.ui.home.drawMoonPhase
import com.aizen.glassweather.ui.home.upcoming
import com.aizen.glassweather.ui.shared
import com.aizen.glassweather.ui.sky.SkyBackground
import com.aizen.glassweather.ui.sky.SkyTime
import com.aizen.glassweather.ui.theme.RainBlue
import com.aizen.glassweather.ui.theme.TextDim
import com.aizen.glassweather.ui.theme.TextFaint
import java.time.LocalDate
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale
import kotlin.math.roundToInt

/** Hourly data must cover (almost) the whole day for the charts; beyond 7 days it doesn't. */
private const val MIN_HOURS = 23

/** Day detail of [s]: looks the forecast up in the home screen's model (shared by the activity). */
@Composable
fun DayScreen(s: Screen.Day, onBack: () -> Unit, vm: HomeViewModel = viewModel()) {
    val context = LocalContext.current
    val state by vm.state.collectAsStateWithLifecycle()
    val settings by SettingsStore.get(context).collectAsStateWithLifecycle()
    val page = state.pages.firstOrNull { it.place.id == s.placeId }
    val f = page?.forecast
    val date = runCatching { LocalDate.parse(s.date) }.getOrNull()
    val nav = LocalNav.current
    if (f == null || date == null) {
        Box(Modifier.fillMaxSize().background(Color(0xFF1C2A3E)), contentAlignment = Alignment.Center) {
            CircularProgressIndicator(color = Color.White)
        }
        return
    }
    DayContent(
        f = f,
        name = page.place.name.ifBlank { stringResource(R.string.my_location) },
        placeId = s.placeId, date = date, src = s.src,
        units = settings.units, system24h = remember { DateFormat.is24HourFormat(context) },
        animate = settings.animations,
        onBack = onBack,
        onDate = { nav.open(s.copy(date = it.toString())) },
    )
}

/**
 * The day screen itself (stateless apart from the chosen tab): sky of that day's weather, a header
 * whose icon, name and bar came from the tapped row, a strip of days, the tabbed hourly chart and a
 * summary grid. Switching day slides the lower part in the direction of travel.
 */
@Composable
internal fun DayContent(
    f: Forecast, name: String, placeId: String, date: LocalDate, src: Int,
    units: Units, system24h: Boolean, animate: Boolean,
    onBack: () -> Unit, onDate: (LocalDate) -> Unit, initialTab: Tab = Tab.TEMP,
) {
    val days = remember(f) { upcoming(f, 16) }
    val day = days.firstOrNull { it.date == date } ?: f.daily.firstOrNull { it.date == date } ?: return
    val scaleDays = remember(f, src) { upcoming(f, src) }.ifEmpty { days }
    val gMin = minOf(scaleDays.minOf { it.min }, day.min)
    val gMax = maxOf(scaleDays.maxOf { it.max }, day.max)
    var tab by rememberSaveable { mutableStateOf(initialTab) }
    val today = LocalDate.now(f.zone)

    Box(Modifier.fillMaxSize().background(Color(0xFF1C2A3E))) {
        Crossfade(Wmo.sky(day.code), animationSpec = tween(700), label = "daySky") { sky ->
            SkyBackground(sky, SkyTime(0f, 0f, 0.5f), Modifier.fillMaxSize(), intensity = Wmo.intensity(day.code),
                wind = day.windMax.toFloat(), animate = animate)
        }
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0x40000000), Color(0x8C000814)))))

        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).statusBarsPadding().navigationBarsPadding()
                .padding(bottom = 24.dp),
        ) {
            TopBar(placeId, date, src, name, onBack)
            Crossfade(day, animationSpec = tween(300), label = "header") { d ->
                Header(d, placeId, src, gMin, gMax, units, if (d.date == today) f.current.temperature else null)
            }
            DayStrip(days, date, units, onDate)
            AnimatedContent(
                date,
                transitionSpec = {
                    val fwd = targetState > initialState
                    (slideInHorizontally(tween(380)) { w -> if (fwd) w / 3 else -w / 3 } + fadeIn(tween(380))) togetherWith
                        (slideOutHorizontally(tween(380)) { w -> if (fwd) -w / 3 else w / 3 } + fadeOut(tween(200)))
                },
                label = "dayBody",
            ) { dt ->
                val d = days.firstOrNull { it.date == dt } ?: day
                Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    val hours = remember(f, dt) { f.hoursOf(dt) }
                    if (hours.size >= MIN_HOURS) {
                        ChartCard(f, hours, dt == today, tab, { tab = it }, units, system24h)
                    } else {
                        GlassCard(Modifier.fillMaxWidth()) {
                            Text(stringResource(R.string.hourly_limit), style = MaterialTheme.typography.bodyMedium,
                                color = TextDim, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp))
                        }
                    }
                    Summary(f, d, units, system24h)
                }
            }
        }
    }
}

@Composable
private fun TopBar(placeId: String, date: LocalDate, src: Int, name: String, onBack: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(start = 4.dp, end = 16.dp, top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, stringResource(R.string.back), tint = Color.White) }
        Column(Modifier.weight(1f)) {
            Text(longDate(date), style = MaterialTheme.typography.titleLarge, color = Color.White, maxLines = 1,
                modifier = Modifier.shared(dayKey(placeId, date.toString(), src, "name"), bounds = true))
            Text(name, style = MaterialTheme.typography.bodyMedium, color = TextDim, maxLines = 1)
        }
    }
}

/** "Saturday, December 5" / "samedi 5 décembre" → capitalised. */
private fun longDate(date: LocalDate): String {
    val loc = Locale.getDefault()
    val pattern = DateFormat.getBestDateTimePattern(loc, "EEEEdMMMM")
    return date.format(DateTimeFormatter.ofPattern(pattern, loc)).replaceFirstChar { it.titlecase(loc) }
}

@Composable
private fun Header(
    d: Forecast.Day, placeId: String, src: Int, gMin: Double, gMax: Double, units: Units, current: Double?,
) {
    val date = d.date.toString()
    Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        WeatherIcon(d.code, true, 104.dp, Modifier.shared(dayKey(placeId, date, src, "icon")), animated = true)
        Spacer(Modifier.width(18.dp))
        Column(Modifier.weight(1f)) {
            Text(stringResource(Wmo.label(d.code)), style = MaterialTheme.typography.titleMedium, color = Color.White)
            Row(verticalAlignment = Alignment.Bottom) {
                Text(units.temp(d.max), color = Color.White, fontSize = 44.sp, fontWeight = FontWeight.Light)
                Text(" / " + units.temp(d.min), color = TextDim, fontSize = 24.sp, fontWeight = FontWeight.Light,
                    modifier = Modifier.padding(bottom = 6.dp))
            }
            RangeBar(
                d.min, d.max, gMin, gMax, index = 0, current = current, animate = false,
                modifier = Modifier.fillMaxWidth(0.85f).height(6.dp).shared(dayKey(placeId, date, src, "bar")),
            )
            Spacer(Modifier.height(8.dp))
            Text(stringResource(R.string.feels_range, units.temp(d.apparentMax), units.temp(d.apparentMin)),
                style = MaterialTheme.typography.bodySmall, color = TextDim)
        }
    }
}

/** Scrollable chips for the 16 days; the chosen one is lit. */
@Composable
private fun DayStrip(days: List<Forecast.Day>, selected: LocalDate, units: Units, onDate: (LocalDate) -> Unit) {
    val index = days.indexOfFirst { it.date == selected }.coerceAtLeast(0)
    val list = rememberLazyListState(initialFirstVisibleItemIndex = (index - 2).coerceAtLeast(0))
    val loc = Locale.getDefault()
    LazyRow(
        state = list,
        contentPadding = PaddingValues(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.fillMaxWidth().padding(bottom = 14.dp),
    ) {
        itemsIndexed(days, key = { _, d -> d.date.toString() }) { _, d ->
            val on = d.date == selected
            val shape = RoundedCornerShape(18.dp)
            Column(
                Modifier.width(58.dp).clip(shape)
                    .then(if (on) Modifier.background(Color(0x40FFFFFF)).border(1.dp, Color(0x66FFFFFF), shape) else Modifier.glass(shape))
                    .clickable { if (!on) onDate(d.date) }
                    .padding(vertical = 8.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(d.date.dayOfWeek.getDisplayName(TextStyle.SHORT, loc).trimEnd('.').replaceFirstChar { it.titlecase(loc) },
                    style = MaterialTheme.typography.labelMedium, color = if (on) Color.White else TextDim)
                Text(d.date.dayOfMonth.toString(), style = MaterialTheme.typography.titleMedium, color = Color.White)
                WeatherIcon(d.code, true, 24.dp, Modifier.padding(vertical = 2.dp))
                Text(units.temp(d.max), style = MaterialTheme.typography.labelMedium, color = Color.White)
            }
        }
    }
}

@Composable
private fun ChartCard(
    f: Forecast, hours: List<Forecast.Hour>, isToday: Boolean, tab: Tab, onTab: (Tab) -> Unit,
    units: Units, system24h: Boolean,
) {
    val context = LocalContext.current
    GlassCard(Modifier.fillMaxWidth()) {
        Tabs(tab, onTab)
        Spacer(Modifier.height(14.dp))
        Crossfade(tab, animationSpec = tween(250), label = "chart") { t ->
            val data = remember(f, hours, t, units, system24h) { chartData(context, t, f, hours, isToday, units, system24h) }
            Column {
                DayChart(data, key = t to hours.first().time, modifier = Modifier.fillMaxWidth().height(210.dp))
                Spacer(Modifier.height(10.dp))
                Legend(t)
            }
        }
    }
}

/** Four equal tabs over a pill that slides (with a little spring) to the chosen one. */
@Composable
private fun Tabs(tab: Tab, onTab: (Tab) -> Unit) {
    val names = listOf(R.string.tab_temp, R.string.tab_rain, R.string.tab_wind, R.string.tab_uv)
    val pos by animateFloatAsState(tab.ordinal.toFloat(), spring(dampingRatio = 0.75f, stiffness = 500f), label = "tab")
    BoxWithConstraints(Modifier.fillMaxWidth().height(38.dp).clip(RoundedCornerShape(19.dp)).background(Color(0x1FFFFFFF))) {
        val w = maxWidth / 4
        Box(Modifier.offset { androidx.compose.ui.unit.IntOffset((w * pos).roundToPx(), 0) }.width(w).fillMaxHeight().padding(3.dp).clip(RoundedCornerShape(16.dp)).background(Color(0x40FFFFFF)))
        Row(Modifier.fillMaxSize()) {
            names.forEachIndexed { i, res ->
                val on = i == tab.ordinal
                Box(
                    Modifier.weight(1f).fillMaxHeight().clip(RoundedCornerShape(16.dp)).clickable { onTab(Tab.entries[i]) },
                    contentAlignment = Alignment.Center,
                ) {
                    Text(stringResource(res), style = MaterialTheme.typography.labelLarge, maxLines = 1,
                        color = if (on) Color.White else TextDim)
                }
            }
        }
    }
}

@Composable
private fun Legend(t: Tab) {
    @Composable
    fun item(color: Color, text: String, dashed: Boolean = false, brush: Brush? = null) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Canvas(Modifier.size(width = 14.dp, height = 8.dp)) {
                if (dashed) {
                    drawLine(color, androidx.compose.ui.geometry.Offset(0f, size.height / 2), androidx.compose.ui.geometry.Offset(size.width, size.height / 2),
                        2.dp.toPx(), pathEffect = androidx.compose.ui.graphics.PathEffect.dashPathEffect(floatArrayOf(6f, 4f)))
                } else {
                    val r = androidx.compose.ui.geometry.CornerRadius(3.dp.toPx())
                    if (brush != null) drawRoundRect(brush, cornerRadius = r) else drawRoundRect(color, cornerRadius = r)
                }
            }
            Spacer(Modifier.width(6.dp))
            Text(text, style = MaterialTheme.typography.bodySmall, color = TextDim)
        }
    }
    Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        when (t) {
            Tab.TEMP -> { item(Color.White, stringResource(R.string.tab_temp), brush = Brush.horizontalGradient(listOf(Color(0xFF4FB3E8), Color(0xFF5CCDA8), Color(0xFFF2D04C), Color(0xFFF59E4A)))); item(Color(0xB3FFFFFF), stringResource(R.string.tile_feels), dashed = true) }
            Tab.RAIN -> { item(Color(0x667FC4FF), stringResource(R.string.legend_chance)); item(RainBlue, stringResource(R.string.legend_amount)) }
            Tab.WIND -> { item(Color(0xFF9AD8FF), stringResource(R.string.legend_speed)); item(Color(0x559AD8FF), stringResource(R.string.legend_gusts)) }
            Tab.UV -> Charts.UvColors.forEachIndexed { i, c -> if (i < 4) item(c, stringArrayResource(R.array.uv_levels)[i]) }
        }
    }
}

/** Builds what [DayChart] draws for [tab], converting to the user's units. */
internal fun chartData(
    c: Context, tab: Tab, f: Forecast, hours: List<Forecast.Hour>, isToday: Boolean, units: Units, system24h: Boolean,
): ChartData {
    val hourFmt = units.hourFormatter(system24h)
    val timeFmt = units.timeFormatter(system24h)
    val labels = hours.map { h ->
        val t = Units.at(h.time, f.zone)
        if (t.hour % 6 == 0) t.format(hourFmt) else null
    }
    val now = if (isToday && hours.isNotEmpty()) {
        ((System.currentTimeMillis() - hours.first().time) / Forecast.HOUR.toFloat()).takeIf { it in 0f..hours.size.toFloat() }
    } else null
    val time = hours.map { Units.at(it.time, f.zone).format(timeFmt) }
    val french = Format.french
    val uvNames = c.resources.getStringArray(R.array.uv_levels)
    return when (tab) {
        Tab.TEMP -> {
            val main = hours.map { units.tempValue(it.temperature) }
            val hi = main.indices.maxByOrNull { main[it] } ?: 0
            val lo = main.indices.minByOrNull { main[it] } ?: 0
            ChartData(
                tab, hours, main, hours.map { units.tempValue(it.apparent) }, hours.map { it.temperature }, labels,
                hours.mapIndexed { i, h -> "${time[i]} · ${units.temp(h.temperature)} · ${c.getString(R.string.tip_feels, units.temp(h.apparent))}" },
                now, mapOf(hi to units.temp(hours[hi].temperature), lo to units.temp(hours[lo].temperature)),
            )
        }
        Tab.RAIN -> ChartData(
            tab, hours, hours.map { it.rainChance.toDouble() }, hours.map { it.precipitation }, emptyList(), labels,
            hours.mapIndexed { i, h -> "${time[i]} · ${h.rainChance} % · ${units.precip(h.precipitation)}" }, now,
        )
        Tab.WIND -> ChartData(
            tab, hours, hours.map { units.windValue(it.windSpeed) }, hours.map { units.windValue(it.windGusts) }, emptyList(), labels,
            hours.mapIndexed { i, h ->
                "${time[i]} · ${units.wind(h.windSpeed)} ${Units.compass(h.windDir, french)} · ${c.getString(R.string.tip_gusts, units.wind(h.windGusts))}"
            },
            now,
        )
        Tab.UV -> ChartData(
            tab, hours, hours.map { it.uv }, emptyList(), emptyList(), labels,
            hours.mapIndexed { i, h -> "${time[i]} · UV ${h.uv.roundToInt()} · ${uvNames[Charts.uvLevel(h.uv)]}" }, now,
        )
    }
}

/** 2×3 grid: rain, wind, UV, sun, moon, humidity of that day. */
@Composable
private fun Summary(f: Forecast, d: Forecast.Day, units: Units, system24h: Boolean) {
    val stats = remember(f, d.date) { f.dayStats(d.date) }
    val timeFmt = remember(units, system24h) { units.timeFormatter(system24h) }
    val phase = remember(d.date) { Moon.phase(d.date.atTime(12, 0).toInstant(ZoneOffset.UTC)) }
    val french = Format.french
    val tiles: List<@Composable (Modifier) -> Unit> = listOf(
        { m -> SumTile(stringResource(R.string.tab_rain), units.precip(d.precipSum), stringResource(R.string.rain_chance_max, d.rainChance), m) },
        { m ->
            SumTile(stringResource(R.string.tile_wind), units.wind(d.windMax),
                stringResource(R.string.tip_gusts, units.wind(d.gustsMax)) + " · " + Units.compass(d.windDir, french), m)
        },
        { m -> SumTile(stringResource(R.string.tile_uv), d.uvMax.roundToInt().toString(), stringArrayResource(R.array.uv_levels)[Charts.uvLevel(d.uvMax)], m) },
        { m ->
            val mins = (d.daylight / 60).roundToInt()
            SumTile(stringResource(R.string.tile_sun),
                "↑ " + Units.at(d.sunrise, f.zone).format(timeFmt) + "\n↓ " + Units.at(d.sunset, f.zone).format(timeFmt),
                if (d.daylight > 0) stringResource(R.string.daylight, mins / 60, mins % 60) else "", m, small = true)
        },
        { m ->
            SumTile(stringResource(R.string.tile_moon), stringArrayResource(R.array.moon_phases)[Moon.phaseIndex(phase)],
                stringResource(R.string.moon_lit, (Moon.illumination(phase) * 100).roundToInt()), m, small = true) {
                Canvas(Modifier.size(34.dp)) { drawMoonPhase(phase) }
            }
        },
        { m ->
            SumTile(stringResource(R.string.tile_humidity), stats?.let { "${it.avgHumidity} %" } ?: "--",
                stringResource(R.string.avg_day), m)
        },
    )
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        tiles.chunked(2).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) { row.forEach { it(Modifier.weight(1f).height(128.dp)) } }
        }
    }
}

@Composable
private fun SumTile(
    title: String, big: String, sub: String, modifier: Modifier, small: Boolean = false,
    extra: (@Composable () -> Unit)? = null,
) {
    Column(modifier.glass().padding(14.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(title.uppercase(), style = MaterialTheme.typography.labelMedium, color = TextDim, modifier = Modifier.weight(1f), maxLines = 1)
            extra?.invoke()
        }
        Spacer(Modifier.weight(1f))
        Text(big, color = Color.White, maxLines = 2,
            style = if (small) MaterialTheme.typography.titleMedium else MaterialTheme.typography.headlineSmall)
        if (sub.isNotEmpty()) Text(sub, style = MaterialTheme.typography.bodySmall, color = TextFaint, maxLines = 1)
    }
}
