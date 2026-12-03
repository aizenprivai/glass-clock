package com.aizen.glassclock

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.res.ColorStateList
import android.widget.RemoteViews
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/**
 * 2×2 weather widget. Same data (Prefs/Forecast) and same refresh machinery as the clock;
 * it borrows the first clock widget's look (theme, accent, opacity) so both match.
 */
class WeatherWidget : AppWidgetProvider() {

    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        update(context, manager, ids)
        WidgetUpdater.scheduleTicks(context)
    }

    override fun onEnabled(context: Context) {
        WidgetUpdater.scheduleTicks(context)
        WeatherWorker.schedule(context, refreshNow = true)
    }

    override fun onDisabled(context: Context) {
        WidgetUpdater.stopIfNoWidgets(context)
    }

    companion object {
        private val HOURS = arrayOf(
            intArrayOf(R.id.ww_h1_time, R.id.ww_h1_icon, R.id.ww_h1_temp),
            intArrayOf(R.id.ww_h2_time, R.id.ww_h2_icon, R.id.ww_h2_temp),
            intArrayOf(R.id.ww_h3_time, R.id.ww_h3_icon, R.id.ww_h3_temp),
        )

        fun ids(c: Context): IntArray = AppWidgetManager.getInstance(c)
            .getAppWidgetIds(ComponentName(c, WeatherWidget::class.java))

        fun updateAll(c: Context) {
            val ids = ids(c)
            if (ids.isNotEmpty()) update(c, AppWidgetManager.getInstance(c), ids)
        }

        fun update(c: Context, manager: AppWidgetManager, ids: IntArray) {
            val views = build(c)
            ids.forEach { manager.updateAppWidget(it, views) }
        }

        fun build(c: Context): RemoteViews {
            val v = RemoteViews(c.packageName, R.layout.widget_weather)
            val cfg = WidgetUpdater.firstClockConfig(c)
            val p = cfg.palette(c)
            v.setColorStateList(R.id.widget_root, "setBackgroundTintList", ColorStateList.valueOf(p.card))
            v.setColorStateList(R.id.widget_root, "setForegroundTintList", ColorStateList.valueOf(p.stroke))
            v.setInt(R.id.glass, "setImageAlpha", p.glass)
            v.setTextColor(R.id.ww_temp, p.primary)
            v.setTextColor(R.id.ww_condition, p.accent)
            v.setTextColor(R.id.ww_range, p.secondary)
            v.setColorStateList(R.id.ww_icon, "setImageTintList", ColorStateList.valueOf(p.accent))
            for (h in HOURS) {
                v.setTextColor(h[0], p.secondary)
                v.setColorStateList(h[1], "setImageTintList", ColorStateList.valueOf(p.accent))
                v.setTextColor(h[2], p.primary)
            }

            val f = Prefs.forecast(c)
            if (f == null) {
                v.setTextViewText(R.id.ww_temp, "--°")
                v.setTextViewText(R.id.ww_condition, c.getString(
                    when {
                        Prefs.hasLocation(c) -> R.string.wx_unknown
                        Prefs.isAuto(c) -> R.string.label_locating
                        else -> R.string.label_set_location
                    }))
                v.setTextViewText(R.id.ww_range, "")
            } else {
                v.setTextViewText(R.id.ww_temp, "${Math.round(f.current.temperature)}°")
                v.setImageViewResource(R.id.ww_icon, Wmo.icon(f.current.code, f.current.isDay))
                v.setTextViewText(R.id.ww_condition, RainSoon.label(c, f) ?: c.getString(Wmo.label(f.current.code)))
                v.setTextViewText(R.id.ww_range, f.today()?.let { "${Math.round(it.min)}° / ${Math.round(it.max)}°" } ?: "")
                val fmt = DateTimeFormatter.ofPattern(if (cfg.is24h(c)) "HH:mm" else "h a")
                // The next three full hours (skip the current one).
                f.upcomingHours().drop(1).take(3).forEachIndexed { i, h ->
                    v.setTextViewText(HOURS[i][0], Instant.ofEpochMilli(h.time).atZone(ZoneId.systemDefault()).format(fmt))
                    v.setImageViewResource(HOURS[i][1], Wmo.icon(h.code, h.isDay))
                    v.setTextViewText(HOURS[i][2], "${Math.round(h.temperature)}°")
                }
            }
            v.setOnClickPendingIntent(R.id.widget_root, PendingIntent.getActivity(
                c, 30, Intent(c, ForecastActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            ))
            return v
        }
    }
}
