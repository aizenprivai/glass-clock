package com.aizen.glassclock.clock.live

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.aizen.glassclock.R
import com.aizen.glassclock.clock.alarm.RingService
import com.aizen.glassclock.clock.data.ClockStore
import com.aizen.glassclock.clock.domain.Alarm
import com.aizen.glassclock.clock.domain.ClockTimer
import com.aizen.glassclock.clock.domain.Durations
import com.aizen.glassclock.clock.domain.Stopwatch
import com.aizen.glassclock.clock.ui.ClockActivity

/**
 * The ongoing notifications of running timers, the stopwatch and snoozes. They are Android 16
 * **Live Updates** (promoted ongoing notifications), which HyperOS shows in the **Hyper Island**
 * (confirmed on HyperOS 3.0, docs/HYPEROS.md). They count by themselves (chronometer), so nothing
 * runs in the background between user actions.
 *
 * Running: no short text, so the island can show the live chronometer. Paused: a short text with
 * the frozen time.
 */
object LiveNotifications {

    const val CH_RING = "alarm_ring"
    const val CH_LIVE = "live"
    const val CH_MISSED = "missed"

    private const val ID_TIMER = 2000
    private const val ID_STOPWATCH = 3000
    private const val ID_SNOOZE = 4000
    private const val ID_MISSED = 5000

    fun ensureChannels(c: Context) {
        val nm = c.getSystemService(NotificationManager::class.java)
        if (nm.getNotificationChannel(CH_RING) == null) {
            nm.createNotificationChannel(
                NotificationChannel(CH_RING, c.getString(R.string.ch_ring), NotificationManager.IMPORTANCE_HIGH).apply {
                    // The service plays the sound itself on the alarm stream.
                    setSound(null, null)
                    enableVibration(false)
                    lockscreenVisibility = Notification.VISIBILITY_PUBLIC
                },
            )
        }
        if (nm.getNotificationChannel(CH_LIVE) == null) {
            nm.createNotificationChannel(
                NotificationChannel(CH_LIVE, c.getString(R.string.ch_live), NotificationManager.IMPORTANCE_DEFAULT).apply {
                    setSound(null, null)
                    enableVibration(false)
                    setShowBadge(false)
                },
            )
        }
        if (nm.getNotificationChannel(CH_MISSED) == null) {
            nm.createNotificationChannel(
                NotificationChannel(CH_MISSED, c.getString(R.string.ch_missed), NotificationManager.IMPORTANCE_DEFAULT),
            )
        }
    }

    /** Re-posts every live notification from the store (after a reboot or an update). */
    fun refreshAll(c: Context) {
        val store = ClockStore.get(c)
        store.timers.value.forEach { timer(c, it) }
        stopwatch(c, store.stopwatch.value)
        val now = System.currentTimeMillis()
        store.alarms.value.forEach { if (it.snoozeUntil > now) snooze(c, it) else cancelSnooze(c, it.id) }
    }

    /** Running or paused timer → its live notification; idle or done → none. */
    fun timer(c: Context, t: ClockTimer) {
        val nm = NotificationManagerCompat.from(c)
        val id = ID_TIMER + t.id
        val title = t.label.ifEmpty { c.getString(R.string.clk_timer) }
        when (t.state) {
            ClockTimer.State.RUNNING -> {
                val end = android.text.format.DateFormat.getTimeFormat(c).format(java.util.Date(t.endAt))
                post(c, id, live(c, ClockActivity.TAB_TIMERS)
                    .setSmallIcon(R.drawable.ic_stat_timer)
                    .setContentTitle(title)
                    .setContentText(c.getString(R.string.clk_ends_at, end))
                    .setWhen(t.endAt).setShowWhen(true).setUsesChronometer(true).setChronometerCountDown(true)
                    .addAction(0, c.getString(R.string.clk_pause), action(c, ClockActionReceiver.TIMER_PAUSE, t.id))
                    .addAction(0, c.getString(R.string.clk_plus_minute), action(c, ClockActionReceiver.TIMER_PLUS, t.id))
                    .addAction(0, c.getString(R.string.clk_reset), action(c, ClockActionReceiver.TIMER_RESET, t.id))
                    .build())
            }
            ClockTimer.State.PAUSED -> {
                val left = Durations.clock(t.remainingMs)
                post(c, id, live(c, ClockActivity.TAB_TIMERS)
                    .setSmallIcon(R.drawable.ic_stat_timer)
                    .setContentTitle(title)
                    .setContentText(c.getString(R.string.clk_paused_left, left))
                    .setShortCriticalText(left)
                    .addAction(0, c.getString(R.string.clk_resume), action(c, ClockActionReceiver.TIMER_RESUME, t.id))
                    .addAction(0, c.getString(R.string.clk_reset), action(c, ClockActionReceiver.TIMER_RESET, t.id))
                    .build())
            }
            else -> nm.cancel(id)
        }
    }

    fun stopwatch(c: Context, s: Stopwatch) {
        val nm = NotificationManagerCompat.from(c)
        if (s.isIdle) return nm.cancel(ID_STOPWATCH)
        val now = System.currentTimeMillis()
        val b = live(c, ClockActivity.TAB_STOPWATCH)
            .setSmallIcon(R.drawable.ic_stat_stopwatch)
            .setContentTitle(c.getString(R.string.clk_stopwatch))
        if (s.running) {
            b.setWhen(now - s.elapsed(now)).setShowWhen(true).setUsesChronometer(true)
                .setContentText(if (s.laps.isEmpty()) null else c.getString(R.string.clk_lap_n, s.laps.size + 1))
                .addAction(0, c.getString(R.string.clk_pause), action(c, ClockActionReceiver.SW_PAUSE, 0))
                .addAction(0, c.getString(R.string.clk_lap), action(c, ClockActionReceiver.SW_LAP, 0))
        } else {
            val t = Durations.clock(s.accumulatedMs, roundUp = false)
            b.setContentText(c.getString(R.string.clk_paused_at, t)).setShortCriticalText(t)
                .addAction(0, c.getString(R.string.clk_resume), action(c, ClockActionReceiver.SW_RESUME, 0))
                .addAction(0, c.getString(R.string.clk_reset), action(c, ClockActionReceiver.SW_RESET, 0))
        }
        post(c, ID_STOPWATCH, b.build())
    }

    /** "Snoozed · rings at 07:10", counting down, with a button to cancel the snooze. */
    fun snooze(c: Context, a: Alarm) {
        val at = android.text.format.DateFormat.getTimeFormat(c).format(java.util.Date(a.snoozeUntil))
        post(c, ID_SNOOZE + a.id, live(c, ClockActivity.TAB_ALARMS)
            .setSmallIcon(R.drawable.ic_alarm)
            .setContentTitle(c.getString(R.string.clk_snoozed))
            .setContentText(listOf(a.label, c.getString(R.string.clk_rings_at, at)).filter { it.isNotEmpty() }.joinToString(" · "))
            .setWhen(a.snoozeUntil).setShowWhen(true).setUsesChronometer(true).setChronometerCountDown(true)
            .addAction(0, c.getString(R.string.clk_dismiss_snooze), action(c, ClockActionReceiver.SNOOZE_CANCEL, a.id))
            .build())
    }

    fun cancelSnooze(c: Context, alarmId: Int) = NotificationManagerCompat.from(c).cancel(ID_SNOOZE + alarmId)

    /** An alarm rang for the whole ring time without an answer. */
    fun missed(c: Context, r: RingService.Ring) {
        ensureChannels(c)
        val time = android.text.format.DateFormat.getTimeFormat(c).format(java.util.Date(r.since))
        val n = NotificationCompat.Builder(c, CH_MISSED)
            .setSmallIcon(R.drawable.ic_alarm)
            .setContentTitle(c.getString(R.string.clk_missed, time))
            .setContentText(c.getString(R.string.clk_missed_backup))
            .setContentIntent(open(c, ClockActivity.TAB_ALARMS))
            .setAutoCancel(true)
            .build()
        post(c, ID_MISSED + r.id, n)
    }

    private fun live(c: Context, tab: Int): NotificationCompat.Builder {
        ensureChannels(c)
        return NotificationCompat.Builder(c, CH_LIVE)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setCategory(NotificationCompat.CATEGORY_STOPWATCH)
            .setRequestPromotedOngoing(true)
            .setContentIntent(open(c, tab))
    }

    private fun open(c: Context, tab: Int) = PendingIntent.getActivity(
        c, 100 + tab, Intent(c, ClockActivity::class.java).putExtra(ClockActivity.EXTRA_TAB, tab)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    private fun action(c: Context, action: String, id: Int) = PendingIntent.getBroadcast(
        c, action.hashCode() * 31 + id,
        Intent(c, ClockActionReceiver::class.java).setAction(action).putExtra(ClockActionReceiver.EXTRA_ID, id),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    private fun post(c: Context, id: Int, n: Notification) {
        val nm = NotificationManagerCompat.from(c)
        if (!nm.areNotificationsEnabled()) return
        try {
            nm.notify(id, n)
        } catch (_: SecurityException) {
            // Notification permission revoked meanwhile: nothing to show.
        }
    }
}
