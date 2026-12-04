package com.aizen.glassclock.clock.live

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.aizen.glassclock.clock.alarm.AlarmScheduler
import com.aizen.glassclock.clock.data.ClockStore

/** Buttons of the live notifications (timer, stopwatch, snooze). Not exported. */
class ClockActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val id = intent.getIntExtra(EXTRA_ID, 0)
        when (intent.action) {
            TIMER_PAUSE -> Timers.pause(context, id)
            TIMER_RESUME -> Timers.start(context, id)
            TIMER_PLUS -> Timers.plusMinute(context, id)
            TIMER_RESET -> Timers.reset(context, id)
            SW_PAUSE -> Stopwatches.pause(context)
            SW_RESUME -> Stopwatches.start(context)
            SW_LAP -> Stopwatches.lap(context)
            SW_RESET -> Stopwatches.reset(context)
            SNOOZE_CANCEL -> cancelSnooze(context, id)
        }
    }

    companion object {
        const val EXTRA_ID = "id"
        const val TIMER_PAUSE = "com.aizen.glassclock.action.TIMER_PAUSE"
        const val TIMER_RESUME = "com.aizen.glassclock.action.TIMER_RESUME"
        const val TIMER_PLUS = "com.aizen.glassclock.action.TIMER_PLUS"
        const val TIMER_RESET = "com.aizen.glassclock.action.TIMER_RESET"
        const val SW_PAUSE = "com.aizen.glassclock.action.SW_PAUSE"
        const val SW_RESUME = "com.aizen.glassclock.action.SW_RESUME"
        const val SW_LAP = "com.aizen.glassclock.action.SW_LAP"
        const val SW_RESET = "com.aizen.glassclock.action.SW_RESET"
        const val SNOOZE_CANCEL = "com.aizen.glassclock.action.SNOOZE_CANCEL"

        /** Drops a pending snooze of alarm [id] (the alarm itself stays on). */
        fun cancelSnooze(c: Context, id: Int) {
            val store = ClockStore.get(c)
            val a = store.alarm(id) ?: return LiveNotifications.cancelSnooze(c, id)
            val cleared = a.copy(snoozeUntil = 0)
            store.putAlarm(cleared)
            AlarmScheduler.schedule(c, cleared)
            LiveNotifications.cancelSnooze(c, id)
        }
    }
}
