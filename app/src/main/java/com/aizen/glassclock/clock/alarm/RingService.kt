package com.aizen.glassclock.clock.alarm

import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import com.aizen.glassclock.R
import com.aizen.glassclock.clock.data.ClockStore
import com.aizen.glassclock.clock.domain.AlarmSchedule
import com.aizen.glassclock.clock.live.LiveNotifications
import com.aizen.glassclock.clock.live.Timers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.time.ZonedDateTime

/**
 * Rings an alarm or a finished timer. Runs in the foreground only while ringing (no permanent
 * service, which HyperOS would kill anyway). Shows a full-screen [AlarmActivity] when the phone is
 * locked or asleep, a heads-up notification with Stop / Snooze when it is in use.
 *
 * If nobody answers within the user's ring time (10 min by default), it goes quiet and a single
 * backup ring follows 5 minutes later.
 */
class RingService : Service() {

    /** What is ringing, for [AlarmActivity]. */
    data class Ring(val kind: AlarmScheduler.Kind, val id: Int, val label: String, val since: Long)

    private lateinit var ringer: Ringer
    private val handler = Handler(Looper.getMainLooper())
    private var wake: PowerManager.WakeLock? = null
    private val timeout = Runnable { unanswered() }

    override fun onCreate() {
        super.onCreate()
        ringer = Ringer(this)
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_RING -> {
                val kind = runCatching { AlarmScheduler.Kind.valueOf(intent.getStringExtra(AlarmScheduler.EXTRA_KIND)!!) }
                    .getOrNull()
                val id = intent.getIntExtra(AlarmScheduler.EXTRA_ID, -1)
                if (kind == null || !ring(kind, id)) finishIfIdle()
            }
            ACTION_STOP -> stop()
            ACTION_SNOOZE -> snooze()
            ACTION_PLUS_MINUTE -> plusMinute()
            else -> finishIfIdle()
        }
        return START_NOT_STICKY
    }

    /** Starts ringing; false if the alarm/timer no longer exists (deleted since it was armed). */
    private fun ring(kind: AlarmScheduler.Kind, id: Int): Boolean {
        val store = ClockStore.get(this)
        val settings = store.settings.value
        val label: String
        when (kind) {
            AlarmScheduler.Kind.TIMER -> {
                val t = store.timer(id) ?: return false
                label = t.label.ifEmpty { getString(R.string.clk_timer) }
                Timers.finished(this, id)
                ringer.start(settings.sound, 0, settings.vibrate)
            }
            else -> {
                val a = store.alarm(id) ?: return false
                // An ALARM fire for an alarm turned off since it was armed: ignore.
                if (kind == AlarmScheduler.Kind.ALARM && !a.enabled) return false
                label = a.label
                val now = ZonedDateTime.now()
                val after = AlarmSchedule.afterRing(a, now)
                store.putAlarm(after)
                AlarmScheduler.schedule(this, after, now)
                LiveNotifications.cancelSnooze(this, id)
                ringer.start(a.sound, if (kind == AlarmScheduler.Kind.BACKUP) 0 else a.gradualSeconds, a.vibrate)
            }
        }
        // A new ring replaces whatever was ringing.
        handler.removeCallbacks(timeout)
        val r = Ring(kind, id, label, System.currentTimeMillis())
        _ringing.value = r
        ServiceCompat.startForeground(
            this, NOTIF_ID, notification(r),
            if (Build.VERSION.SDK_INT >= 34) ServiceInfo.FOREGROUND_SERVICE_TYPE_SYSTEM_EXEMPTED else 0,
        )
        acquireWake()
        handler.postDelayed(timeout, settings.ringMinutes * 60_000L)
        return true
    }

    private fun stop() {
        _ringing.value?.let { r -> if (r.kind == AlarmScheduler.Kind.TIMER) Timers.dismissDone(this, r.id) }
        end()
    }

    private fun snooze() {
        val r = _ringing.value ?: return end()
        if (r.kind == AlarmScheduler.Kind.TIMER) return stop()
        val store = ClockStore.get(this)
        val a = store.alarm(r.id) ?: return end()
        val until = System.currentTimeMillis() + a.snoozeMinutes * 60_000L
        val snoozed = a.copy(snoozeUntil = until)
        store.putAlarm(snoozed)
        AlarmScheduler.schedule(this, snoozed)
        LiveNotifications.snooze(this, snoozed)
        end()
    }

    private fun plusMinute() {
        val r = _ringing.value ?: return end()
        if (r.kind == AlarmScheduler.Kind.TIMER) Timers.plusMinute(this, r.id)
        end()
    }

    /** Nobody answered: go quiet, tell the user, and (for alarms) ring once more in 5 minutes. */
    private fun unanswered() {
        val r = _ringing.value
        if (r != null && r.kind != AlarmScheduler.Kind.TIMER && r.kind != AlarmScheduler.Kind.BACKUP) {
            AlarmScheduler.scheduleBackup(this, r.id, System.currentTimeMillis() + BACKUP_DELAY_MS)
        }
        if (r != null && r.kind != AlarmScheduler.Kind.TIMER) LiveNotifications.missed(this, r)
        if (r != null && r.kind == AlarmScheduler.Kind.TIMER) Timers.dismissDone(this, r.id)
        end()
    }

    private fun end() {
        handler.removeCallbacks(timeout)
        ringer.stop()
        _ringing.value = null
        wake?.takeIf { it.isHeld }?.release()
        wake = null
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    private fun finishIfIdle() {
        if (_ringing.value == null) {
            // startForegroundService() promises a startForeground(): honour it, then leave.
            ServiceCompat.startForeground(
                this, NOTIF_ID, quietNotification(),
                if (Build.VERSION.SDK_INT >= 34) ServiceInfo.FOREGROUND_SERVICE_TYPE_SYSTEM_EXEMPTED else 0,
            )
            end()
        }
    }

    override fun onDestroy() {
        handler.removeCallbacks(timeout)
        ringer.stop()
        _ringing.value = null
        wake?.takeIf { it.isHeld }?.release()
        super.onDestroy()
    }

    private fun acquireWake() {
        if (wake?.isHeld == true) return
        wake = getSystemService(PowerManager::class.java)
            .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "GlassClock:ring")
            .apply { acquire(30 * 60_000L) }
    }

    private fun notification(r: Ring): android.app.Notification {
        LiveNotifications.ensureChannels(this)
        val full = PendingIntent.getActivity(
            this, 1, Intent(this, AlarmActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_USER_ACTION),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val isTimer = r.kind == AlarmScheduler.Kind.TIMER
        val title = if (isTimer) getString(R.string.clk_timer_done) else r.label.ifEmpty { getString(R.string.clk_alarm) }
        val text = if (isTimer) r.label else android.text.format.DateFormat.getTimeFormat(this).format(java.util.Date(r.since))
        return NotificationCompat.Builder(this, LiveNotifications.CH_RING)
            .setSmallIcon(if (isTimer) R.drawable.ic_stat_timer else R.drawable.ic_alarm)
            .setContentTitle(title)
            .setContentText(text)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setOngoing(true)
            .setFullScreenIntent(full, true)
            .setContentIntent(full)
            .addAction(0, getString(R.string.clk_stop), self(ACTION_STOP))
            .addAction(
                0,
                getString(if (isTimer) R.string.clk_plus_minute else R.string.clk_snooze),
                self(if (isTimer) ACTION_PLUS_MINUTE else ACTION_SNOOZE),
            )
            .build()
    }

    private fun quietNotification() = NotificationCompat.Builder(this, LiveNotifications.CH_RING)
        .setSmallIcon(R.drawable.ic_alarm)
        .setContentTitle(getString(R.string.clk_alarm))
        .setSilent(true)
        .build()

    private fun self(action: String) = PendingIntent.getService(
        this, action.hashCode(), Intent(this, RingService::class.java).setAction(action),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    companion object {
        const val ACTION_RING = "com.aizen.glassclock.action.RING"
        const val ACTION_STOP = "com.aizen.glassclock.action.STOP"
        const val ACTION_SNOOZE = "com.aizen.glassclock.action.SNOOZE"
        const val ACTION_PLUS_MINUTE = "com.aizen.glassclock.action.PLUS_MINUTE"
        const val NOTIF_ID = 1000
        const val BACKUP_DELAY_MS = 5 * 60_000L

        private val _ringing = MutableStateFlow<Ring?>(null)
        val ringing: StateFlow<Ring?> = _ringing

        /** Sends [action] (stop, snooze, +1 min) to the ringing service. */
        fun send(c: Context, action: String) {
            c.startService(Intent(c, RingService::class.java).setAction(action))
        }

        fun nm(c: Context) = c.getSystemService(NotificationManager::class.java)
    }
}
