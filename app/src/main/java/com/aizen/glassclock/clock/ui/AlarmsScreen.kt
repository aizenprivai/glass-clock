package com.aizen.glassclock.clock.ui

import android.content.Context
import android.text.format.DateFormat
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aizen.glassclock.R
import com.aizen.glassclock.clock.domain.Alarm
import com.aizen.glassclock.clock.domain.AlarmSchedule
import com.aizen.glassclock.ui.components.glass
import com.aizen.glassclock.ui.theme.Amber
import com.aizen.glassclock.ui.theme.TextDim
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.TextStyle
import java.util.Locale

/** Alarms tab: "next alarm in…" header, one glass card per alarm, "New alarm" button. */
@Composable
fun AlarmsScreen(alarms: List<Alarm>, onToggle: (Alarm, Boolean) -> Unit, onOpen: (Alarm?) -> Unit) {
    val now by rememberNow(60_000)
    val zoned = ZonedDateTime.ofInstant(Instant.ofEpochMilli(now), ZoneId.systemDefault())
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        NextAlarmHeader(alarms, zoned)
        if (alarms.isEmpty()) {
            EmptyCard(stringResource(R.string.clk_no_alarms), stringResource(R.string.clk_no_alarms_sub))
        }
        alarms.forEach { a -> AlarmCard(a, zoned, onToggle = { onToggle(a, it) }, onClick = { onOpen(a) }) }
        Pill(stringResource(R.string.clk_new_alarm), Modifier.fillMaxWidth(), primary = true, icon = R.drawable.ic_plus) { onOpen(null) }
    }
}

@Composable
private fun NextAlarmHeader(alarms: List<Alarm>, now: ZonedDateTime) {
    val next = AlarmSchedule.nextOfAll(alarms, now) ?: return
    val ring = ZonedDateTime.ofInstant(Instant.ofEpochMilli(next), now.zone)
    Column(Modifier.fillMaxWidth().padding(horizontal = 6.dp)) {
        Text(stringResource(R.string.clk_next_alarm).uppercase(), style = MaterialTheme.typography.labelMedium, color = TextDim)
        Text(
            untilText(LocalContext.current, now, ring) + " · " + dayAndTime(LocalContext.current, now, ring),
            style = MaterialTheme.typography.titleMedium, color = Color.White,
        )
    }
}

@Composable
private fun AlarmCard(a: Alarm, now: ZonedDateTime, onToggle: (Boolean) -> Unit, onClick: () -> Unit) {
    val ctx = LocalContext.current
    val res = androidx.compose.ui.platform.LocalResources.current
    val dim = if (a.enabled) 1f else 0.55f
    Row(
        Modifier.fillMaxWidth().glass().clickable(onClick = onClick).padding(start = 20.dp, end = 12.dp, top = 14.dp, bottom = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(timeAnnotated(ctx, a.hour, a.minute), style = heroDigits(52).copy(color = Color.White.copy(alpha = dim)))
            val parts = buildList {
                add(daysText(ctx, a.days))
                if (a.label.isNotEmpty()) add(a.label)
                if (a.snoozeUntil > now.toInstant().toEpochMilli()) add(res.getString(R.string.clk_snoozed))
                else if (a.skipDate != null && a.enabled) add(res.getString(R.string.clk_skipping, shortDate(a.skipDate)))
            }
            Text(parts.joinToString(" · "), style = MaterialTheme.typography.bodyMedium,
                color = if (a.enabled) TextDim else TextDim.copy(alpha = 0.5f))
        }
        Spacer(Modifier.width(8.dp))
        GlassSwitch(a.enabled, onToggle)
    }
}

/** "07:00" (24 h) or "7:00 AM" with a small AM/PM, following the phone's setting. */
fun timeAnnotated(c: Context, hour: Int, minute: Int) = buildAnnotatedString {
    if (DateFormat.is24HourFormat(c)) {
        append("%02d:%02d".format(hour, minute))
    } else {
        val h = (hour + 11) % 12 + 1
        append("%d:%02d".format(h, minute))
        withStyle(SpanStyle(fontSize = 18.sp, letterSpacing = 0.sp, color = Amber)) { append(if (hour < 12) " AM" else " PM") }
    }
}

/** "Every day", "Weekdays", "Weekend", "Once" or "Mon, Wed, Fri". */
fun daysText(c: Context, days: Int, locale: Locale = Locale.getDefault()): String = when (days) {
    0 -> c.getString(R.string.clk_once)
    Alarm.EVERY_DAY -> c.getString(R.string.clk_every_day)
    Alarm.WEEKDAYS -> c.getString(R.string.clk_weekdays)
    Alarm.WEEKEND -> c.getString(R.string.clk_weekend)
    else -> DayOfWeek.entries.filter { days and Alarm.bit(it) != 0 }
        .joinToString(", ") { it.getDisplayName(TextStyle.SHORT, locale).trimEnd('.') }
}

/** "7 h 12 min" until the ring (rounded up to the minute). */
fun untilText(c: Context, now: ZonedDateTime, ring: ZonedDateTime): String {
    val (h, m) = AlarmSchedule.untilText(now, ring)
    return when {
        h == 0L -> c.getString(R.string.clk_in_m, m)
        m == 0L -> c.getString(R.string.clk_in_h, h)
        else -> c.getString(R.string.clk_in_hm, h, m)
    }
}

/** "today 07:00", "tomorrow 07:00" or "Sat 07:00". */
fun dayAndTime(c: Context, now: ZonedDateTime, ring: ZonedDateTime): String {
    val time = DateFormat.getTimeFormat(c).format(java.util.Date(ring.toInstant().toEpochMilli()))
    val day = when (ring.toLocalDate()) {
        now.toLocalDate() -> c.getString(R.string.clk_today)
        now.toLocalDate().plusDays(1) -> c.getString(R.string.clk_tomorrow)
        else -> ring.dayOfWeek.getDisplayName(TextStyle.SHORT, Locale.getDefault()).trimEnd('.')
    }
    return "$day $time"
}

fun shortDate(d: LocalDate): String =
    d.format(java.time.format.DateTimeFormatter.ofPattern("d MMM", Locale.getDefault())).trimEnd('.')
