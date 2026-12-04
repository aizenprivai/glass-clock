package com.aizen.glassclock.island

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.aizen.glassclock.R

/**
 * Hyper Island probe: posts the two kinds of "live" notification the clock app will use, so we can
 * see on a real phone what HyperOS shows for each.
 *
 * - [postLiveUpdate]: an Android 16 Live Update (promoted ongoing notification with ProgressStyle and
 *   a short status-bar text). This is the standard API HyperOS 3.1+ maps to the Hyper Island; on
 *   other Android 16 phones it becomes a status-bar chip.
 * - [postClassic]: a plain ongoing countdown notification, the fallback on systems that don't
 *   promote it.
 *
 * Both count down by themselves (chronometer), so nothing runs in the background.
 */
object IslandNotifications {

    const val CHANNEL = "island_probe"
    private const val ID_LIVE = 4101
    private const val ID_CLASSIC = 4102

    /** Creates the probe channel (default importance: Live Updates are refused on MIN/LOW channels). */
    fun ensureChannel(context: Context) {
        val nm = context.getSystemService(NotificationManager::class.java)
        if (nm.getNotificationChannel(CHANNEL) != null) return
        nm.createNotificationChannel(
            NotificationChannel(
                CHANNEL,
                context.getString(R.string.island_channel),
                NotificationManager.IMPORTANCE_DEFAULT,
            ).apply { setSound(null, null) },
        )
    }

    /** What the system says about promoted (Live Update) notifications for this app. */
    fun promotionStatus(context: Context): PromotionStatus {
        if (Build.VERSION.SDK_INT < 36) return PromotionStatus.UNSUPPORTED
        val nm = context.getSystemService(NotificationManager::class.java)
        return if (nm.canPostPromotedNotifications()) PromotionStatus.ALLOWED else PromotionStatus.BLOCKED
    }

    /** Posts a Live Update counting down [minutes]; returns false when notifications are off. */
    fun postLiveUpdate(context: Context, minutes: Int): Boolean {
        ensureChannel(context)
        val end = System.currentTimeMillis() + minutes * 60_000L
        // A segmented bar (one segment per minute) with a fixed "elapsed" point: enough to see how
        // the island and the shade draw ProgressStyle.
        val style = NotificationCompat.ProgressStyle()
            .setProgressSegments(List(minutes) { NotificationCompat.ProgressStyle.Segment(1) })
            .setProgress(0)
            .setStyledByProgress(true)
        val n = baseBuilder(context, end)
            .setContentTitle(context.getString(R.string.island_live_title))
            .setContentText(context.getString(R.string.island_live_text, minutes))
            .setStyle(style)
            .setRequestPromotedOngoing(true)
            .setShortCriticalText(context.getString(R.string.island_short, minutes))
            .build()
        return notify(context, ID_LIVE, n)
    }

    /** Posts an ordinary ongoing countdown notification (fallback path). */
    fun postClassic(context: Context, minutes: Int): Boolean {
        ensureChannel(context)
        val end = System.currentTimeMillis() + minutes * 60_000L
        val n = baseBuilder(context, end)
            .setContentTitle(context.getString(R.string.island_classic_title))
            .setContentText(context.getString(R.string.island_live_text, minutes))
            .build()
        return notify(context, ID_CLASSIC, n)
    }

    /** Removes both probe notifications. */
    fun cancelAll(context: Context) {
        NotificationManagerCompat.from(context).apply {
            cancel(ID_LIVE)
            cancel(ID_CLASSIC)
        }
    }

    /** Shared parts: ongoing, counting down to [end], tap opens the probe, "Stop" action. */
    private fun baseBuilder(context: Context, end: Long): NotificationCompat.Builder {
        val open = PendingIntent.getActivity(
            context, 0, Intent(context, IslandProbeActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val stop = PendingIntent.getBroadcast(
            context, 0, Intent(context, IslandActionReceiver::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        return NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_alarm)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setCategory(NotificationCompat.CATEGORY_STOPWATCH)
            .setWhen(end)
            .setShowWhen(true)
            .setUsesChronometer(true)
            .setChronometerCountDown(true)
            .setTimeoutAfter(end - System.currentTimeMillis())
            .setContentIntent(open)
            .addAction(0, context.getString(R.string.island_stop), stop)
    }

    private fun notify(context: Context, id: Int, n: android.app.Notification): Boolean {
        val nm = NotificationManagerCompat.from(context)
        if (!nm.areNotificationsEnabled()) return false
        try {
            nm.notify(id, n)
        } catch (_: SecurityException) {
            return false
        }
        return true
    }

    /** Result of [promotionStatus]. */
    enum class PromotionStatus { UNSUPPORTED, ALLOWED, BLOCKED }
}
