package com.aizen.glassclock

import android.Manifest
import android.app.AlarmManager
import android.content.ContentUris
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.BatteryManager
import android.provider.AlarmClock
import android.provider.CalendarContract
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale

/** Content of one right-column slot: icon, big value, small label, tap target. */
object InfoRows {

    enum class Type(val title: Int) {
        WEATHER(R.string.info_weather),
        ALARM(R.string.info_alarm),
        BATTERY(R.string.info_battery),
        SUN(R.string.info_sun),
        CALENDAR(R.string.info_calendar),
    }

    class Row(val icon: Int, val value: String, val label: String, val tap: Intent)

    fun row(c: Context, type: Type, cfg: WidgetConfig): Row = when (type) {
        Type.WEATHER -> weather(c)
        Type.ALARM -> alarm(c, cfg)
        Type.BATTERY -> battery(c)
        Type.SUN -> sun(c, cfg)
        Type.CALENDAR -> calendar(c, cfg)
    }

    private fun timeFmt(c: Context, cfg: WidgetConfig): DateTimeFormatter =
        DateTimeFormatter.ofPattern(if (cfg.is24h(c)) "HH:mm" else "h:mm")

    private fun local(ms: Long) = Instant.ofEpochMilli(ms).atZone(ZoneId.systemDefault())

    private fun day(ms: Long) = local(ms).dayOfWeek.getDisplayName(TextStyle.SHORT, Locale.getDefault())

    private fun openApp(c: Context) = Intent(c, MainActivity::class.java)

    private fun weather(c: Context): Row {
        val f = Prefs.forecast(c)
        if (!Prefs.hasLocation(c) || f == null) {
            val label = when {
                Prefs.hasLocation(c) -> R.string.wx_unknown
                Prefs.isAuto(c) -> R.string.label_locating
                else -> R.string.label_set_location
            }
            return Row(R.drawable.ic_partly, "--°", c.getString(label), openApp(c))
        }
        val cur = f.current
        val condition = RainSoon.label(c, f) ?: c.getString(Wmo.label(cur.code))
        // Min/max first: if the label is too long, the ellipsis eats the words, not the numbers.
        val label = f.today()?.takeIf { !it.min.isNaN() && !it.max.isNaN() }
            ?.let { "${Math.round(it.min)}°/${Math.round(it.max)}° · $condition" } ?: condition
        return Row(Wmo.icon(cur.code, cur.isDay), "${Math.round(cur.temperature)}°", label,
            Intent(c, ForecastActivity::class.java))
    }

    private fun alarm(c: Context, cfg: WidgetConfig): Row {
        val tap = Intent(c, com.aizen.glassclock.clock.ui.ClockActivity::class.java).setAction(AlarmClock.ACTION_SHOW_ALARMS)
        val trigger = c.getSystemService(AlarmManager::class.java)?.nextAlarmClock?.triggerTime
            ?: return Row(R.drawable.ic_alarm, "--:--", c.getString(R.string.label_next_alarm), tap)
        // More than 24 h away: say which day, otherwise "07:00" would be misleading.
        val label = if (trigger - System.currentTimeMillis() > 24L * 3600_000L) {
            c.getString(R.string.label_next_alarm_day, day(trigger))
        } else {
            c.getString(R.string.label_next_alarm)
        }
        return Row(R.drawable.ic_alarm, local(trigger).format(timeFmt(c, cfg)), label, tap)
    }

    private fun battery(c: Context): Row {
        val bm = c.getSystemService(BatteryManager::class.java)
        val level = bm?.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY) ?: -1
        val label = if (bm?.isCharging == true) R.string.label_charging else R.string.label_battery
        return Row(
            R.drawable.ic_bolt, if (level in 0..100) "$level%" else "--%", c.getString(label),
            Intent(Intent.ACTION_POWER_USAGE_SUMMARY)
        )
    }

    /** Next sunrise or sunset, whichever comes first, from the last weather fetch. */
    private fun sun(c: Context, cfg: WidgetConfig): Row {
        val now = System.currentTimeMillis()
        val next = Prefs.forecast(c)?.sunEvents()?.firstOrNull { it.first > now }
            ?: return Row(R.drawable.ic_sunrise, "--:--", c.getString(
                if (Prefs.weatherEnabled(c)) R.string.label_sunrise else R.string.label_set_location), openApp(c))
        val rise = next.second
        return Row(
            if (rise) R.drawable.ic_sunrise else R.drawable.ic_sunset,
            local(next.first).format(timeFmt(c, cfg)),
            c.getString(if (rise) R.string.label_sunrise else R.string.label_sunset),
            openApp(c)
        )
    }

    fun hasCalendar(c: Context) =
        c.checkSelfPermission(Manifest.permission.READ_CALENDAR) == PackageManager.PERMISSION_GRANTED

    /** Next (or ongoing) timed event in the coming 7 days, from every visible calendar. */
    private fun calendar(c: Context, cfg: WidgetConfig): Row {
        if (!hasCalendar(c)) {
            return Row(R.drawable.ic_calendar, "--:--", c.getString(R.string.label_allow_calendar), openApp(c))
        }
        val calApp = Intent(Intent.ACTION_VIEW, CalendarContract.CONTENT_URI.buildUpon()
            .appendPath("time").appendPath(System.currentTimeMillis().toString()).build())
        val now = System.currentTimeMillis()
        val proj = arrayOf(
            CalendarContract.Instances.EVENT_ID, CalendarContract.Instances.TITLE,
            CalendarContract.Instances.BEGIN, CalendarContract.Instances.END,
            CalendarContract.Instances.ALL_DAY,
        )
        val cursor = try {
            CalendarContract.Instances.query(c.contentResolver, proj, now, now + 7 * 86_400_000L)
        } catch (e: SecurityException) {
            null
        }
        var best: Triple<Long, String, Long>? = null // eventId, title, begin
        cursor?.use { cur ->
            // query() can't filter: skip all-day events and ones already over.
            while (cur.moveToNext()) {
                val begin = cur.getLong(2)
                val end = cur.getLong(3)
                if (cur.getInt(4) == 1 || end <= now) continue
                if (best == null || begin < best!!.third) {
                    best = Triple(cur.getLong(0), cur.getString(1) ?: "", begin)
                }
            }
        }
        val ev = best ?: return Row(R.drawable.ic_calendar, "—", c.getString(R.string.label_no_events), calApp)
        val today = local(ev.third).toLocalDate() == LocalDate.now()
        val title = ev.second.ifBlank { c.getString(R.string.info_calendar) }
        return Row(
            R.drawable.ic_calendar,
            local(ev.third).format(timeFmt(c, cfg)),
            if (today) title else "${day(ev.third)} · $title",
            Intent(Intent.ACTION_VIEW, ContentUris.withAppendedId(CalendarContract.Events.CONTENT_URI, ev.first))
        )
    }
}
