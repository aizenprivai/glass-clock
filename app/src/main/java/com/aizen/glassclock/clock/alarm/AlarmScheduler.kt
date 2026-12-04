package com.aizen.glassclock.clock.alarm

import androidx.core.net.toUri
import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import com.aizen.glassclock.clock.data.ClockStore
import com.aizen.glassclock.clock.domain.Alarm
import com.aizen.glassclock.clock.domain.AlarmSchedule
import com.aizen.glassclock.clock.domain.ClockTimer
import com.aizen.glassclock.clock.ui.ClockActivity
import java.time.ZonedDateTime

/**
 * Arms the system alarms. Alarms and snoozes use [AlarmManager.setAlarmClock]: exact, exempt from
 * Doze and battery saving, and shown as the "next alarm" (status-bar icon, widgets). Timers use
 * [AlarmManager.setExactAndAllowWhileIdle] so they don't pose as the next alarm.
 *
 * Every alarm owns three request codes (ring, snooze, backup), every timer one, so re-arming one
 * never disturbs another.
 */
object AlarmScheduler {

    const val ACTION_FIRE = "com.aizen.glassclock.action.FIRE"
    const val EXTRA_KIND = "kind"
    const val EXTRA_ID = "id"

    /** What fired. */
    enum class Kind { ALARM, SNOOZE, BACKUP, TIMER }

    private fun am(c: Context) = c.getSystemService(AlarmManager::class.java)

    /** Re-arms every alarm and running timer (boot, time change, app update, first launch). */
    fun rescheduleAll(c: Context) {
        val store = ClockStore.get(c)
        store.alarms.value.forEach { schedule(c, it) }
        store.timers.value.forEach { scheduleTimer(c, it) }
    }

    /** Arms (or disarms, if off) the next ring and pending snooze of [alarm]. */
    fun schedule(c: Context, alarm: Alarm, now: ZonedDateTime = ZonedDateTime.now()) {
        cancel(c, alarm.id)
        AlarmSchedule.next(alarm, now)?.let { ring ->
            setClock(c, ring.toInstant().toEpochMilli(), fire(c, Kind.ALARM, alarm.id))
        }
        if (alarm.snoozeUntil > now.toInstant().toEpochMilli()) {
            setClock(c, alarm.snoozeUntil, fire(c, Kind.SNOOZE, alarm.id))
        }
    }

    /** Removes the ring, snooze and backup of alarm [id]. */
    fun cancel(c: Context, id: Int) {
        for (k in listOf(Kind.ALARM, Kind.SNOOZE, Kind.BACKUP)) {
            existing(c, k, id)?.let { am(c).cancel(it); it.cancel() }
        }
    }

    /** One extra ring of alarm [id] at [at] when the first one went unanswered. */
    fun scheduleBackup(c: Context, id: Int, at: Long) = setClock(c, at, fire(c, Kind.BACKUP, id))

    /** Arms the end of a running timer; cancels it otherwise. */
    fun scheduleTimer(c: Context, t: ClockTimer) {
        existing(c, Kind.TIMER, t.id)?.let { am(c).cancel(it); it.cancel() }
        if (t.state == ClockTimer.State.RUNNING) {
            am(c).setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, t.endAt, fire(c, Kind.TIMER, t.id))
        }
    }

    private fun setClock(c: Context, at: Long, operation: PendingIntent) {
        val show = PendingIntent.getActivity(
            c, 0, Intent(c, ClockActivity::class.java), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        am(c).setAlarmClock(AlarmManager.AlarmClockInfo(at, show), operation)
    }

    private fun intent(c: Context, kind: Kind, id: Int) = Intent(c, AlarmReceiver::class.java)
        .setAction(ACTION_FIRE)
        // Unique data per (kind, id): PendingIntents differing only by extras would be merged.
        .setData("glassclock://fire/${kind.name.lowercase()}/$id".toUri())
        .putExtra(EXTRA_KIND, kind.name)
        .putExtra(EXTRA_ID, id)

    private fun code(kind: Kind, id: Int) = id * 4 + kind.ordinal

    private fun fire(c: Context, kind: Kind, id: Int): PendingIntent = PendingIntent.getBroadcast(
        c, code(kind, id), intent(c, kind, id), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    private fun existing(c: Context, kind: Kind, id: Int): PendingIntent? = PendingIntent.getBroadcast(
        c, code(kind, id), intent(c, kind, id), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_NO_CREATE,
    )
}
