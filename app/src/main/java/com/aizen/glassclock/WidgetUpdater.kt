package com.aizen.glassclock

import android.app.AlarmManager
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.res.ColorStateList
import android.os.SystemClock
import android.provider.AlarmClock
import android.util.SizeF
import android.widget.RemoteViews
import java.time.LocalTime
import java.time.ZoneId

/** Builds the widget's RemoteViews and keeps the cheap periodic refresh armed. */
object WidgetUpdater {

    const val ACTION_TICK = "com.aizen.glassclock.TICK"
    const val ACTION_MIDNIGHT = "com.aizen.glassclock.MIDNIGHT"

    /** Weather older than this gets a catch-up fetch on the next tick. */
    private const val WEATHER_STALE_MS = 45L * 60_000L

    private const val REQ_TICK = 1
    private const val REQ_MIDNIGHT = 2
    private const val REQ_CLOCK = 10
    private const val REQ_SLOT = 20

    /** Any of our widgets (clock, weather or agenda) on a home screen? */
    fun hasWidgets(context: Context): Boolean =
        ids(context).isNotEmpty() || WeatherWidget.ids(context).isNotEmpty() ||
            AgendaWidget.ids(context).isNotEmpty()

    /** Redraws every widget of every kind. */
    fun updateAll(context: Context) {
        val ids = ids(context)
        if (ids.isNotEmpty()) update(context, AppWidgetManager.getInstance(context), ids)
        WeatherWidget.updateAll(context)
        AgendaWidget.updateAll(context)
    }

    /** Look of the first clock widget, borrowed by the weather widget so both match. */
    fun firstClockConfig(context: Context): WidgetConfig =
        ids(context).firstOrNull()?.let { WidgetConfig.load(context, it) } ?: WidgetConfig()

    /** Called when the last widget of one kind goes: stop background work only if none are left. */
    fun stopIfNoWidgets(context: Context) {
        if (hasWidgets(context)) return
        cancelTicks(context)
        WeatherWorker.cancel(context)
        AgendaWorker.cancel(context)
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
        style(context, v, cfg)

        // Day progress: minutes since local midnight, out of 1440.
        val now = LocalTime.now()
        v.setProgressBar(R.id.day_progress, 1440, now.hour * 60 + now.minute, false)

        // Clock / date formats. TextClock picks format12Hour or format24Hour from the system
        // setting, so forcing 12 h or 24 h means giving both the same pattern.
        val clock = when (cfg.timeFormat) {
            1 -> "HH:mm" to "HH:mm"
            2 -> "h:mm" to "h:mm"
            else -> "h:mm" to "HH:mm"
        }
        v.setCharSequence(R.id.time, "setFormat12Hour", clock.first)
        v.setCharSequence(R.id.time, "setFormat24Hour", clock.second)
        v.setCharSequence(R.id.date, "setFormat12Hour", cfg.datePattern)
        v.setCharSequence(R.id.date, "setFormat24Hour", cfg.datePattern)

        cfg.slots.forEachIndexed { i, type ->
            val row = InfoRows.row(context, type, cfg)
            val ids = SLOTS[i]
            v.setImageViewResource(ids[1], row.icon)
            v.setTextViewText(ids[2], row.value)
            v.setTextViewText(ids[3], row.label)
            v.setOnClickPendingIntent(ids[0], activityIntent(context, REQ_SLOT + i, row.tap))
        }
        v.setOnClickPendingIntent(R.id.clock_area, activityIntent(context, REQ_CLOCK, Intent(context, com.aizen.glassclock.clock.ui.ClockActivity::class.java).setAction(AlarmClock.ACTION_SHOW_ALARMS)))
        return v
    }

    /** Colours from the widget's theme, applied through remotable tint setters (API 31). */
    private fun style(context: Context, v: RemoteViews, cfg: WidgetConfig) {
        val p = cfg.palette(context)
        v.setColorStateList(R.id.widget_root, "setBackgroundTintList", ColorStateList.valueOf(p.card))
        v.setColorStateList(R.id.widget_root, "setForegroundTintList", ColorStateList.valueOf(p.stroke))
        Glass.apply(v, cfg, p)
        v.setColorStateList(R.id.divider, "setImageTintList", ColorStateList.valueOf(p.divider))
        v.setTextColor(R.id.day, p.accent)
        v.setTextColor(R.id.time, p.primary)
        v.setTextColor(R.id.date, p.secondary)
        v.setColorStateList(R.id.day_progress, "setProgressTintList", ColorStateList.valueOf(p.accent))
        v.setColorStateList(R.id.day_progress, "setProgressBackgroundTintList", ColorStateList.valueOf(p.track))
        for (slot in SLOTS) {
            v.setColorStateList(slot[1], "setImageTintList", ColorStateList.valueOf(p.accent))
            v.setTextColor(slot[2], p.primary)
            v.setTextColor(slot[3], p.secondary)
        }
    }

    /** Per slot: row, icon, value, label view ids. */
    private val SLOTS = arrayOf(
        intArrayOf(R.id.slot1_row, R.id.slot1_icon, R.id.slot1_value, R.id.slot1_label),
        intArrayOf(R.id.slot2_row, R.id.slot2_icon, R.id.slot2_value, R.id.slot2_label),
        intArrayOf(R.id.slot3_row, R.id.slot3_icon, R.id.slot3_value, R.id.slot3_label),
    )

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
        AgendaWorker.arm(context)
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
