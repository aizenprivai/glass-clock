package com.aizen.glassclock.clock.ui

import android.text.format.DateFormat
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.aizen.glassclock.R
import com.aizen.glassclock.clock.data.Cities
import com.aizen.glassclock.clock.data.City
import com.aizen.glassclock.ui.components.glass
import com.aizen.glassclock.ui.sky.Sky
import com.aizen.glassclock.ui.sky.SkyPalette
import com.aizen.glassclock.ui.sky.SkyTime
import com.aizen.glassclock.ui.theme.Amber
import com.aizen.glassclock.ui.theme.TextDim
import java.time.Instant
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale

/** World tab: local time, then one card per city with its own sky and the gap with here. */
@Composable
fun WorldScreen(zones: List<String>, onAdd: () -> Unit, onRemove: (String) -> Unit) {
    val now by rememberNow(1000)
    val ctx = LocalContext.current
    val here = ZonedDateTime.ofInstant(Instant.ofEpochMilli(now), ZoneId.systemDefault())
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 8.dp)) {
            Text(
                DateFormat.getTimeFormat(ctx).format(java.util.Date(now)),
                style = heroDigits(96),
            )
            Text(
                here.format(DateTimeFormatter.ofLocalizedDate(FormatStyle.FULL).withLocale(Locale.getDefault()))
                    .replaceFirstChar { it.uppercase() },
                style = MaterialTheme.typography.titleMedium, color = TextDim,
            )
        }
        if (zones.isEmpty()) EmptyCard(stringResource(R.string.clk_no_cities), stringResource(R.string.clk_no_cities_sub))
        zones.forEach { z -> CityCard(z, now, here, onRemove) }
        Pill(stringResource(R.string.clk_add_city), Modifier.fillMaxWidth(), primary = true, icon = R.drawable.ic_plus) { onAdd() }
    }
}

@Composable
private fun CityCard(zone: String, now: Long, here: ZonedDateTime, onRemove: (String) -> Unit) {
    val ctx = LocalContext.current
    val z = runCatching { ZoneId.of(zone) }.getOrNull() ?: return
    val there = ZonedDateTime.ofInstant(Instant.ofEpochMilli(now), z)
    val (top, bottom) = SkyPalette.colors(Sky.CLEAR, skyTimeIn(there))
    val shape = RoundedCornerShape(24.dp)
    Row(
        Modifier.fillMaxWidth().clip(shape)
            // The city's own sky, darkened a little so the glass and white text read well.
            .background(Brush.verticalGradient(listOf(top, bottom)))
            .background(Color(0x33000000))
            .glass(shape)
            .padding(start = 20.dp, end = 4.dp, top = 14.dp, bottom = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(Cities.name(zone), style = MaterialTheme.typography.titleMedium, color = Color.White)
            Text(gapText(ctx, here, there), style = MaterialTheme.typography.bodyMedium, color = Color.White.copy(alpha = 0.75f))
        }
        val fmt = DateFormat.getTimeFormat(ctx).apply { timeZone = java.util.TimeZone.getTimeZone(zone) }
        Text(fmt.format(java.util.Date(now)), style = heroDigits(44))
        IconButton(onClick = { onRemove(zone) }) {
            Icon(painterResource(R.drawable.ic_close), stringResource(R.string.clk_remove), tint = Color.White.copy(alpha = 0.6f))
        }
    }
}

/** Light of the moment at a place, with sunrise at 07:00 and sunset at 19:00 local time. */
fun skyTimeIn(t: ZonedDateTime): SkyTime {
    val day = t.toLocalDate()
    fun at(h: Int) = day.atTime(h, 0).atZone(t.zone).toInstant().toEpochMilli()
    return SkyTime.of(t.toInstant().toEpochMilli(), at(7), at(19))
}

/** "Today, +6 h", "Tomorrow, +9 h 30", "Same time". */
fun gapText(c: android.content.Context, here: ZonedDateTime, there: ZonedDateTime): String {
    val diffMin = (there.offset.totalSeconds - here.offset.totalSeconds) / 60
    val day = when (there.toLocalDate().compareTo(here.toLocalDate())) {
        0 -> c.getString(R.string.clk_today_cap)
        in 1..Int.MAX_VALUE -> c.getString(R.string.clk_tomorrow_cap)
        else -> c.getString(R.string.clk_yesterday_cap)
    }
    if (diffMin == 0) return day + ", " + c.getString(R.string.clk_same_time)
    val sign = if (diffMin > 0) "+" else "−"
    val h = kotlin.math.abs(diffMin) / 60
    val m = kotlin.math.abs(diffMin) % 60
    return "$day, $sign" + (if (m == 0) c.getString(R.string.clk_n_h, h) else c.getString(R.string.clk_n_h_m, h, m))
}

/** City search (offline, translated names); tapping one adds it. */
@Composable
fun CityPicker(existing: List<String>, onPick: (City) -> Unit) {
    val all = remember { Cities.all() }
    var query by remember { mutableStateOf("") }
    val results = remember(query) { Cities.search(query, all).filter { it.zone !in existing }.take(200) }
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        OutlinedTextField(
            query, { query = it }, singleLine = true,
            placeholder = { Text(stringResource(R.string.clk_search_city), color = TextDim) },
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = Amber, unfocusedBorderColor = Color(0x33FFFFFF), cursorColor = Amber,
                focusedTextColor = Color.White, unfocusedTextColor = Color.White,
            ),
            modifier = Modifier.fillMaxWidth(),
        )
        LazyColumn(Modifier.fillMaxWidth().glass()) {
            items(results, key = { it.zone }) { city ->
                Row(
                    Modifier.fillMaxWidth().clickable { onPick(city) }.padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(city.name, style = MaterialTheme.typography.bodyLarge, color = Color.White, modifier = Modifier.weight(1f))
                    Spacer(Modifier.width(8.dp))
                    Text(city.zone.substringBefore('/').replace('_', ' '), style = MaterialTheme.typography.bodySmall, color = TextDim)
                }
            }
        }
    }
}
