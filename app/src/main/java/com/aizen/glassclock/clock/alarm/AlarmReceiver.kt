package com.aizen.glassclock.clock.alarm

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.content.ContextCompat

/**
 * An alarm, snooze, backup or timer is due: hand it to [RingService], which rings in the foreground.
 * Starting a foreground service from here is allowed because exact alarms are exempt from the
 * background-start limits.
 */
class AlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != AlarmScheduler.ACTION_FIRE) return
        ContextCompat.startForegroundService(
            context,
            Intent(context, RingService::class.java)
                .setAction(RingService.ACTION_RING)
                .putExtras(intent),
        )
    }
}

/**
 * Re-arms everything when Android forgets our alarms: after a reboot (also before the first unlock,
 * thanks to device-protected storage), when the clock or time zone changes, and after an update.
 * Also restores the live notifications of running timers, the stopwatch and snoozes.
 */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            Intent.ACTION_BOOT_COMPLETED, Intent.ACTION_LOCKED_BOOT_COMPLETED, Intent.ACTION_MY_PACKAGE_REPLACED,
            Intent.ACTION_TIME_CHANGED, Intent.ACTION_TIMEZONE_CHANGED,
            -> {
                AlarmScheduler.rescheduleAll(context)
                com.aizen.glassclock.clock.live.LiveNotifications.refreshAll(context)
            }
        }
    }
}
