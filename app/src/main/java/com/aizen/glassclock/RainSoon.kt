package com.aizen.glassclock

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.app.Notification
import java.util.Locale

/**
 * Short-term rain from Open-Meteo's 15-min data. Each value is the precipitation of the
 * PRECEDING 15 minutes, so rain in slot t starts around t − 15 min. Native 15-min models
 * cover Central Europe (incl. France: AROME) and North America; elsewhere it's interpolated.
 */
object RainSoon {

    /** mm per 15 min below which we call it dry. */
    private const val WET = 0.1
    private const val SLOT = 15 * 60_000L
    /** Look this far ahead for the label… */
    private const val LABEL_HORIZON = 90 * 60_000L
    /** …and this far for a notification (the worker runs every 30 min). */
    private const val ALERT_HORIZON = 35 * 60_000L

    private const val CHANNEL = "rain"
    private const val NOTIF_ID = 1

    /** Slots as (start, end, mm). */
    private fun slots(f: Forecast) = f.rain15.map { (t, mm) -> Triple(t - SLOT, t, mm) }

    /** Start of the next rain within [horizon], or null if it's raining now or stays dry. */
    private fun nextRainStart(f: Forecast, now: Long, horizon: Long): Long? {
        val s = slots(f).filter { it.second > now }
        if (s.isEmpty() || s.first().third >= WET) return null // raining (or no data)
        return s.firstOrNull { it.third >= WET && it.first - now <= horizon }?.first
    }

    /** End of the current rain within [LABEL_HORIZON], if it's raining now. */
    private fun rainEnd(f: Forecast, now: Long): Long? {
        val s = slots(f).filter { it.second > now }
        if (s.isEmpty() || s.first().third < WET) return null
        return s.firstOrNull { it.third < WET && it.first - now <= LABEL_HORIZON }?.first
    }

    private fun minutes(ms: Long) = maxOf(5, ((ms + 150_000L) / 300_000L * 5).toInt()) // 5-min steps

    /** "Rain in 20 min" / "Rain stops in 30 min", or null when there's nothing to say. */
    fun label(c: Context, f: Forecast, now: Long = System.currentTimeMillis()): String? {
        nextRainStart(f, now, LABEL_HORIZON)?.let { start ->
            return if (start - now < 5 * 60_000L) c.getString(R.string.rain_now)
            else c.getString(R.string.rain_in, minutes(start - now))
        }
        rainEnd(f, now)?.let { end -> return c.getString(R.string.rain_stops, minutes(end - now)) }
        return null
    }

    fun canNotify(c: Context) =
        c.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

    /** Called after each fetch: one notification per rain episode, only if the user opted in. */
    fun maybeNotify(c: Context, f: Forecast) {
        if (!Prefs.rainAlert(c) || !canNotify(c)) return
        val now = System.currentTimeMillis()
        val start = nextRainStart(f, now, ALERT_HORIZON) ?: return
        // Same episode as last time (forecast shifts a bit between fetches)? Stay quiet.
        if (kotlin.math.abs(start - Prefs.lastRainAlert(c)) < 60 * 60_000L) return
        Prefs.setLastRainAlert(c, start)

        val nm = c.getSystemService(NotificationManager::class.java) ?: return
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL, c.getString(R.string.rain_channel), NotificationManager.IMPORTANCE_DEFAULT)
        )
        val mm = slots(f).filter { it.first >= start && it.first < start + 60 * 60_000L }.sumOf { it.third }
        val tap = PendingIntent.getActivity(
            c, 0, Intent(c, ForecastActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val n = Notification.Builder(c, CHANNEL)
            .setSmallIcon(R.drawable.ic_rain)
            .setContentTitle(label(c, f, now) ?: c.getString(R.string.rain_now))
            .setContentText(c.getString(R.string.rain_amount, String.format(Locale.getDefault(), "%.1f", mm)))
            .setContentIntent(tap)
            .setAutoCancel(true)
            .setTimeoutAfter(start + 60 * 60_000L - now) // stale once the rain is over
            .build()
        nm.notify(NOTIF_ID, n)
    }
}
