package com.aizen.glassclock

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.content.Intent
import android.os.Bundle

/**
 * Widget provider. Time/day/date are TextClocks and tick on their own; everything
 * else (day progress, battery, next alarm, weather) is redrawn by [WidgetUpdater]
 * on: the 15-min inexact tick, the system broadcasts in the manifest, and weather fetches.
 */
class GlassClockWidget : AppWidgetProvider() {

    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        WidgetUpdater.update(context, manager, ids)
        WidgetUpdater.scheduleTicks(context)
    }

    override fun onAppWidgetOptionsChanged(
        context: Context, manager: AppWidgetManager, id: Int, newOptions: Bundle
    ) {
        WidgetUpdater.update(context, manager, intArrayOf(id))
    }

    override fun onDeleted(context: Context, ids: IntArray) {
        ids.forEach { WidgetConfig.delete(context, it) }
    }

    override fun onEnabled(context: Context) {
        WidgetUpdater.scheduleTicks(context)
        WeatherWorker.schedule(context, refreshNow = true)
    }

    override fun onDisabled(context: Context) {
        // Last clock removed: stop background wake-ups unless a weather widget still needs them.
        WidgetUpdater.stopIfNoWidgets(context)
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        when (intent.action) {
            WidgetUpdater.ACTION_TICK -> WidgetUpdater.onTick(context)

            WidgetUpdater.ACTION_MIDNIGHT -> {
                WidgetUpdater.updateAll(context)
                WidgetUpdater.scheduleMidnight(context)
            }

            Intent.ACTION_POWER_CONNECTED,
            Intent.ACTION_POWER_DISCONNECTED,
            Intent.ACTION_TIME_CHANGED,
            Intent.ACTION_TIMEZONE_CHANGED,
            Intent.ACTION_DATE_CHANGED,
            android.app.AlarmManager.ACTION_NEXT_ALARM_CLOCK_CHANGED -> {
                WidgetUpdater.updateAll(context)
                if (intent.action == Intent.ACTION_TIME_CHANGED || intent.action == Intent.ACTION_TIMEZONE_CHANGED) {
                    WidgetUpdater.scheduleMidnight(context)
                }
            }

            Intent.ACTION_BOOT_COMPLETED,
            Intent.ACTION_MY_PACKAGE_REPLACED -> {
                // Alarms don't survive reboots/updates: re-arm them.
                if (WidgetUpdater.hasWidgets(context)) {
                    WidgetUpdater.scheduleTicks(context)
                    WeatherWorker.schedule(context, refreshNow = true)
                    AgendaWorker.arm(context)
                }
                WidgetUpdater.updateAll(context)
            }
        }
    }
}
