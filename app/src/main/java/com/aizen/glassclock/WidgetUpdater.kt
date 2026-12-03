package com.aizen.glassclock

import android.app.AlarmManager
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.res.ColorStateList
import android.os.BatteryManager
import android.os.SystemClock
import android.provider.AlarmClock
import android.util.SizeF
import android.widget.RemoteViews
import java.time.Instant
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale

/** Builds the widget's RemoteViews and keeps the cheap periodic refresh armed. */
object WidgetUpdater {

    const val ACTION_TICK = "com.aizen.glassclock.TICK"
    const val ACTION_MIDNIGHT = "com.aizen.glassclock.MIDNIGHT"

    /** Weather older than this gets a catch-up fetch on the next tick. */
    private const val WEATHER_STALE_MS = 45L * 60_000L

    private const val REQ_TICK = 1
    private const val REQ_MIDNIGHT = 2
    private const val REQ_CLOCK = 10
    private const val REQ_BATTERY = 11
    private const val REQ_WEATHER = 12

    fun hasWidgets(context: Context): Boolean = ids(context).isNotEmpty()

    fun updateAll(context: Context) {
        val ids = ids(context)
        if (ids.isNotEmpty()) update(context, AppWidgetManager.getInstance(context), ids)
    }

    fun update(context: Context, manager: AppWidgetManager, ids: IntArray) {
        ids.forEach { manager.updateAppWidget(it, responsive(context, WidgetConfig.load(context, it))) }
    }

    /**
     * One layout per size: the launcher picks the largest entry that fits the widget,
     * so resizing switches layouts without any code running.
     */
    private fun responsive(context: Context, cfg: WidgetConfig): RemoteViews = RemoteViews(
        mapOf(
            SizeF(110f, 100f) to build(context, R.layout.widget_small, cfg),   // 2×2
            SizeF(220f, 40f) to build(context, R.layout.widget_compact, cfg),  // 4×1
            SizeF(250f, 110f) to build(context, R.layout.widget_glass_clock, cfg), // 4×2+
        )
    )

    /**
     * Widget content for one layout; also used for the live preview in [MainActivity].
     * Every layout shares the same view ids; actions on ids a layout lacks are skipped.
     */
    fun build(
        context: Context,
        layout: Int = R.layout.widget_glass_clock,
        cfg: WidgetConfig = WidgetConfig(),
    ): RemoteViews {
        val v = RemoteViews(context.packageName, layout)
        style(v, cfg)

        // Day progress: minutes since local midnight, out of 1440.
        val now = LocalTime.now()
        v.setProgressBar(R.id.day_progress, 1440, now.hour * 60 + now.minute, false)

        bindBattery(context, v)
        bindAlarm(context, v)
        bindWeather(context, v)

        v.setOnClickPendingIntent(R.id.clock_area, activityIntent(context, REQ_CLOCK, Intent(AlarmClock.ACTION_SHOW_ALARMS)))
        v.setOnClickPendingIntent(R.id.alarm_row, activityIntent(context, REQ_CLOCK, Intent(AlarmClock.ACTION_SHOW_ALARMS)))
        v.setOnClickPendingIntent(R.id.battery_row, activityIntent(context, REQ_BATTERY, Intent(Intent.ACTION_POWER_USAGE_SUMMARY)))
        v.setOnClickPendingIntent(R.id.weather_row, activityIntent(context, REQ_WEATHER, Intent(context, MainActivity::class.java)))
        return v
    }

    /** Colours from the widget's config, applied through remotable tint setters (API 31). */
    private fun style(v: RemoteViews, cfg: WidgetConfig) {
        v.setColorStateList(R.id.widget_root, "setBackgroundTintList", ColorStateList.valueOf(cfg.cardColor))
        val accent = ColorStateList.valueOf(cfg.accentColor)
        v.setTextColor(R.id.day, cfg.accentColor)
        v.setColorStateList(R.id.day_progress, "setProgressTintList", accent)
        for (icon in ICONS) v.setColorStateList(icon, "setImageTintList", accent)
    }

    private val ICONS = intArrayOf(R.id.weather_icon, R.id.alarm_icon, R.id.battery_icon)

    private fun bindBattery(context: Context, v: RemoteViews) {
        val bm = context.getSystemService(BatteryManager::class.java)
        val level = bm?.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY) ?: -1
        val charging = bm?.isCharging == true
        v.setTextViewText(R.id.battery_value, if (level in 0..100) "$level%" else "--%")
        v.setTextViewText(
            R.id.battery_label,
            context.getString(if (charging) R.string.label_charging else R.string.label_battery)
        )
    }

    private fun bindAlarm(context: Context, v: RemoteViews) {
        val trigger = context.getSystemService(AlarmManager::class.java)?.nextAlarmClock?.triggerTime
        if (trigger == null) {
            v.setTextViewText(R.id.alarm_value, "--:--")
            v.setTextViewText(R.id.alarm_label, context.getString(R.string.label_next_alarm))
            return
        }
        val at = LocalDateTime.ofInstant(Instant.ofEpochMilli(trigger), ZoneId.systemDefault())
        v.setTextViewText(R.id.alarm_value, at.format(DateTimeFormatter.ofPattern("HH:mm")))
        // More than 24 h away: say which day, otherwise "07:00" would be misleading.
        val label = if (trigger - System.currentTimeMillis() > 24L * 3600_000L) {
            context.getString(
                R.string.label_next_alarm_day,
                at.dayOfWeek.getDisplayName(TextStyle.SHORT, Locale.getDefault())
            )
        } else {
            context.getString(R.string.label_next_alarm)
        }
        v.setTextViewText(R.id.alarm_label, label)
    }

    private fun bindWeather(context: Context, v: RemoteViews) {
        val wx = Prefs.weather(context)
        if (!Prefs.hasLocation(context) || wx == null) {
            v.setTextViewText(R.id.weather_value, "--°")
            v.setTextViewText(
                R.id.weather_label,
                context.getString(
                    when {
                        Prefs.hasLocation(context) -> R.string.wx_unknown
                        Prefs.isAuto(context) -> R.string.label_locating
                        else -> R.string.label_set_location
                    }
                )
            )
            v.setImageViewResource(R.id.weather_icon, R.drawable.ic_partly)
            return
        }
        v.setTextViewText(R.id.weather_value, "${Math.round(wx.temperature)}°")
        v.setTextViewText(R.id.weather_label, context.getString(Wmo.label(wx.code)))
        v.setImageViewResource(R.id.weather_icon, Wmo.icon(wx.code))
    }

    /**
     * Inexact, non-wakeup repeating alarm: costs nothing while the screen is off
     * (it's delivered when the phone wakes up anyway) and needs no exact-alarm permission.
     */
    fun scheduleTicks(context: Context) {
        val am = context.getSystemService(AlarmManager::class.java) ?: return
        am.setInexactRepeating(
            AlarmManager.ELAPSED_REALTIME,
            SystemClock.elapsedRealtime() + AlarmManager.INTERVAL_FIFTEEN_MINUTES,
            AlarmManager.INTERVAL_FIFTEEN_MINUTES,
            tickIntent(context)
        )
        scheduleMidnight(context)
        ChargeWorker.arm(context)
    }

    /**
     * Non-wakeup alarm in a 5-min window after midnight so the day bar resets on time
     * (ACTION_DATE_CHANGED isn't delivered to manifest receivers any more). Re-armed when it fires.
     */
    fun scheduleMidnight(context: Context) {
        val am = context.getSystemService(AlarmManager::class.java) ?: return
        val next = java.time.LocalDate.now().plusDays(1).atStartOfDay(ZoneId.systemDefault())
            .toInstant().toEpochMilli()
        am.setWindow(AlarmManager.RTC, next, 5 * 60_000L, midnightIntent(context))
    }

    /** Periodic tick: redraw, re-arm the charge watcher, catch up on stale weather. */
    fun onTick(context: Context) {
        updateAll(context)
        ChargeWorker.arm(context)
        if (Prefs.weatherEnabled(context) &&
            System.currentTimeMillis() - Prefs.lastFetch(context) > WEATHER_STALE_MS
        ) {
            WeatherWorker.schedule(context, refreshNow = true, replace = false)
        }
    }

    fun cancelTicks(context: Context) {
        context.getSystemService(AlarmManager::class.java)?.apply {
            cancel(tickIntent(context))
            cancel(midnightIntent(context))
        }
        ChargeWorker.cancel(context)
    }

    private fun midnightIntent(context: Context): PendingIntent = PendingIntent.getBroadcast(
        context, REQ_MIDNIGHT,
        Intent(context, GlassClockWidget::class.java).setAction(ACTION_MIDNIGHT),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
    )

    private fun tickIntent(context: Context): PendingIntent = PendingIntent.getBroadcast(
        context, REQ_TICK,
        Intent(context, GlassClockWidget::class.java).setAction(ACTION_TICK),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
    )

    private fun activityIntent(context: Context, req: Int, intent: Intent): PendingIntent =
        PendingIntent.getActivity(
            context, req, intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

    private fun ids(context: Context): IntArray = AppWidgetManager.getInstance(context)
        .getAppWidgetIds(ComponentName(context, GlassClockWidget::class.java))
}
