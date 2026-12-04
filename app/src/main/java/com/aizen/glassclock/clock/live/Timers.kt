package com.aizen.glassclock.clock.live

import android.content.Context
import com.aizen.glassclock.clock.alarm.AlarmScheduler
import com.aizen.glassclock.clock.data.ClockStore
import com.aizen.glassclock.clock.domain.ClockTimer
import com.aizen.glassclock.clock.domain.Stopwatch

/**
 * Timer actions from the screen and the notification buttons. Each one saves the timer, re-arms its
 * end alarm and refreshes its live notification, in that order.
 */
object Timers {

    fun add(c: Context, label: String, durationMs: Long, start: Boolean = true): ClockTimer {
        val store = ClockStore.get(c)
        var t = ClockTimer(store.newId(), label, durationMs)
        if (start) t = t.start(System.currentTimeMillis())
        apply(c, t)
        return t
    }

    fun start(c: Context, id: Int) = update(c, id) { it.start(System.currentTimeMillis()) }
    fun pause(c: Context, id: Int) = update(c, id) { it.pause(System.currentTimeMillis()) }
    fun reset(c: Context, id: Int) = update(c, id) { it.reset() }
    fun plusMinute(c: Context, id: Int) = update(c, id) { it.plusMinute(System.currentTimeMillis()) }

    fun delete(c: Context, id: Int) {
        val store = ClockStore.get(c)
        val t = store.timer(id) ?: return
        val gone = t.reset()
        AlarmScheduler.scheduleTimer(c, gone)
        LiveNotifications.timer(c, gone)
        store.removeTimer(id)
    }

    /** The end alarm fired: the timer is done (the ring service rings). */
    fun finished(c: Context, id: Int) = update(c, id) { it.finished() }

    /** The user stopped the ring: back to idle, ready to start again. */
    fun dismissDone(c: Context, id: Int) = update(c, id) { if (it.state == ClockTimer.State.DONE) it.reset() else it }

    private fun update(c: Context, id: Int, f: (ClockTimer) -> ClockTimer) {
        val t = ClockStore.get(c).timer(id) ?: return
        apply(c, f(t))
    }

    private fun apply(c: Context, t: ClockTimer) {
        ClockStore.get(c).putTimer(t)
        AlarmScheduler.scheduleTimer(c, t)
        LiveNotifications.timer(c, t)
    }
}

/** Stopwatch actions; same pattern as [Timers]. */
object Stopwatches {
    fun start(c: Context) = update(c) { it.start(System.currentTimeMillis()) }
    fun pause(c: Context) = update(c) { it.pause(System.currentTimeMillis()) }
    fun lap(c: Context) = update(c) { it.lap(System.currentTimeMillis()) }
    fun reset(c: Context) = update(c) { it.reset() }

    private fun update(c: Context, f: (Stopwatch) -> Stopwatch) {
        val store = ClockStore.get(c)
        val s = f(store.stopwatch.value)
        store.putStopwatch(s)
        LiveNotifications.stopwatch(c, s)
    }
}
