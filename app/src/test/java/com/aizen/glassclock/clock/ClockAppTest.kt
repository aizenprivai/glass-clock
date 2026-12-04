package com.aizen.glassclock.clock

import android.Manifest
import android.app.AlarmManager
import android.app.Application
import android.app.Notification
import android.app.NotificationManager
import android.content.Intent
import android.provider.AlarmClock
import android.provider.Settings
import androidx.core.app.NotificationCompat
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.aizen.glassclock.clock.alarm.BootReceiver
import com.aizen.glassclock.clock.data.ClockStore
import com.aizen.glassclock.clock.domain.Alarm
import com.aizen.glassclock.clock.domain.AlarmSchedule
import com.aizen.glassclock.clock.live.Stopwatches
import com.aizen.glassclock.clock.live.Timers
import com.aizen.glassclock.clock.ui.ClockActivity
import com.github.takahirom.roborazzi.captureScreenRoboImage
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.ZonedDateTime

/** The clock app on Robolectric: storage, alarm scheduling, Live Update notifications, screens. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [36], qualifiers = "w411dp-h891dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ClockAppTest {
    private val app: Application = ApplicationProvider.getApplicationContext()
    private val am get() = app.getSystemService(AlarmManager::class.java)
    private val nm get() = app.getSystemService(NotificationManager::class.java)
    private val store get() = ClockStore.get(app)

    @Before
    fun setUp() {
        ClockStore.resetForTests()
        shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        Settings.Global.putFloat(app.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 0f)
        // Don't show the notification permission prompt in the screenshots.
        app.getSharedPreferences("glass_ui", 0).edit().putBoolean("asked_notif", true).commit()
    }

    @After
    fun tearDown() = ClockStore.resetForTests()

    @Test
    fun storeSurvivesAReload() {
        val a = Alarm(store.newId(), 6, 45, days = Alarm.WEEKDAYS, label = "Gym")
        store.putAlarm(a)
        store.putCities(listOf("Asia/Tokyo"))
        ClockStore.resetForTests() // a fresh store reads the same file
        assertEquals(listOf(a), store.alarms.value)
        assertEquals(listOf("Asia/Tokyo"), store.cities.value)
    }

    @Test
    fun enabledAlarmIsAnAlarmClockAfterBoot() {
        val a = Alarm(store.newId(), 7, 0, days = Alarm.EVERY_DAY)
        store.putAlarm(a)
        store.putAlarm(Alarm(store.newId(), 8, 0, enabled = false))
        BootReceiver().onReceive(app, Intent(Intent.ACTION_BOOT_COMPLETED))

        val next = am.nextAlarmClock
        assertNotNull(next)
        assertEquals(AlarmSchedule.next(a, ZonedDateTime.now())!!.toInstant().toEpochMilli(), next!!.triggerTime)
        assertEquals(1, shadowOf(am).scheduledAlarms.size)
    }

    @Test
    fun turningAnAlarmOffCancelsIt() {
        val a = Alarm(store.newId(), 7, 0)
        store.putAlarm(a)
        com.aizen.glassclock.clock.alarm.AlarmScheduler.schedule(app, a)
        assertNotNull(am.nextAlarmClock)
        com.aizen.glassclock.clock.alarm.AlarmScheduler.schedule(app, a.copy(enabled = false))
        assertNull(am.nextAlarmClock)
    }

    @Test
    fun runningTimerIsAPromotedCountdown() {
        val t = Timers.add(app, "Pasta", 9 * 60_000L)
        val n = posted().single { it.extras.getCharSequence(Notification.EXTRA_TITLE) == "Pasta" }
        assertTrue(NotificationCompat.isRequestPromotedOngoing(n))
        assertTrue(n.flags and Notification.FLAG_ONGOING_EVENT != 0)
        assertFalse(n.extras.getBoolean(Notification.EXTRA_COLORIZED))
        assertTrue(n.extras.getBoolean(Notification.EXTRA_CHRONOMETER_COUNT_DOWN))
        // The timer's end is armed as an exact alarm.
        assertTrue(shadowOf(am).scheduledAlarms.isNotEmpty())

        Timers.pause(app, t.id)
        val paused = posted().single { it.extras.getCharSequence(Notification.EXTRA_TITLE) == "Pasta" }
        assertNotNull(paused.shortCriticalText)

        Timers.delete(app, t.id)
        assertTrue(posted().none { it.extras.getCharSequence(Notification.EXTRA_TITLE) == "Pasta" })
    }

    @Test
    fun setTimerIntentFromAnotherApp() {
        val i = Intent(app, ClockActivity::class.java).setAction(AlarmClock.ACTION_SET_TIMER)
            .putExtra(AlarmClock.EXTRA_LENGTH, 300).putExtra(AlarmClock.EXTRA_SKIP_UI, true)
        ActivityScenario.launch<ClockActivity>(i).close()
        val t = store.timers.value.single()
        assertEquals(300_000L, t.durationMs)
    }

    @Test
    fun setAlarmIntentFromAnotherApp() {
        val i = Intent(app, ClockActivity::class.java).setAction(AlarmClock.ACTION_SET_ALARM)
            .putExtra(AlarmClock.EXTRA_HOUR, 6).putExtra(AlarmClock.EXTRA_MINUTES, 15)
            .putExtra(AlarmClock.EXTRA_DAYS, arrayListOf(java.util.Calendar.MONDAY, java.util.Calendar.SUNDAY))
            .putExtra(AlarmClock.EXTRA_SKIP_UI, true)
        ActivityScenario.launch<ClockActivity>(i).close()
        val a = store.alarms.value.single()
        assertEquals(6 to 15, a.hour to a.minute)
        assertEquals(Alarm.bit(java.time.DayOfWeek.MONDAY) or Alarm.bit(java.time.DayOfWeek.SUNDAY), a.days)
        assertNotNull(am.nextAlarmClock)
    }

    @Test
    fun screenshots() {
        store.putAlarm(Alarm(store.newId(), 6, 45, days = Alarm.WEEKDAYS, label = "Gym"))
        store.putAlarm(Alarm(store.newId(), 9, 30, days = Alarm.WEEKEND, enabled = false))
        store.putAlarm(Alarm(store.newId(), 14, 0, label = "Call"))
        Timers.add(app, "Pasta", 9 * 60_000L)
        Timers.add(app, "", 25 * 60_000L, start = false)
        Stopwatches.start(app)
        Stopwatches.lap(app)
        store.putCities(listOf("Asia/Tokyo", "America/New_York"))
        for ((tab, name) in listOf(0 to "alarms", 1 to "timers", 2 to "stopwatch", 3 to "world")) {
            val i = Intent(app, ClockActivity::class.java).putExtra(ClockActivity.EXTRA_TAB, tab)
            ActivityScenario.launch<ClockActivity>(i).use {
                captureScreenRoboImage("build/outputs/roborazzi/clock_$name.png")
            }
        }
    }

    private fun posted(): List<Notification> = shadowOf(nm).allNotifications
}
