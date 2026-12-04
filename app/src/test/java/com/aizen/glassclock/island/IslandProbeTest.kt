package com.aizen.glassclock.island

import android.Manifest
import android.app.Application
import android.app.Notification
import android.app.NotificationManager
import android.provider.Settings
import androidx.core.app.NotificationCompat
import com.aizen.glassclock.ui.sky.Backdrop
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.captureScreenRoboImage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Hyper Island probe: what the two test notifications carry, and that the screen renders. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [36])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class IslandProbeTest {

    private val app: Application = ApplicationProvider.getApplicationContext()
    private val nm get() = app.getSystemService(NotificationManager::class.java)

    @Before
    fun setUp() {
        shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        // "Remove animations": the sky and the drops draw one still frame, so the screen goes idle.
        Settings.Global.putFloat(app.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 0f)
    }

    private fun posted(): List<Notification> = shadowOf(nm).allNotifications

    @Test
    fun liveUpdateAsksToBePromotedAndCountsDown() {
        val before = System.currentTimeMillis()
        assertTrue(IslandNotifications.postLiveUpdate(app, 5))

        val n = posted().single()
        // The request Android 16 reads to promote it to the status-bar chip / Hyper Island.
        assertTrue(NotificationCompat.isRequestPromotedOngoing(n))
        // The other promotion rules from the Live Updates docs (developer.android.com, "Create a
        // Live Update notification"): ongoing, a title, an allowed style, not colorized, no custom
        // views. Not n.hasPromotableCharacteristics(): Robolectric ships a pre-release Android 16
        // where that check still *required* colorized, the opposite of the released rule.
        assertTrue(n.flags and Notification.FLAG_ONGOING_EVENT != 0)
        assertFalse(n.extras.getCharSequence(Notification.EXTRA_TITLE).isNullOrEmpty())
        assertFalse(n.extras.getBoolean(Notification.EXTRA_COLORIZED))
        assertTrue(n.contentView == null && n.bigContentView == null && n.headsUpContentView == null)
        assertTrue(n.extras.getBoolean(Notification.EXTRA_CHRONOMETER_COUNT_DOWN))
        assertEquals(Notification.ProgressStyle::class.java.name, n.extras.getString(Notification.EXTRA_TEMPLATE))
        assertEquals("5 min", n.shortCriticalText)
        // Counts down to five minutes from now.
        val end = n.`when`
        assertTrue(end in before + 300_000L..System.currentTimeMillis() + 300_000L)
    }

    @Test
    fun classicNotificationIsNotPromoted() {
        assertTrue(IslandNotifications.postClassic(app, 5))
        val n = posted().single()
        assertFalse(NotificationCompat.isRequestPromotedOngoing(n))
        assertTrue(n.extras.getBoolean(Notification.EXTRA_CHRONOMETER_COUNT_DOWN))
    }

    @Test
    fun stopRemovesBothTests() {
        IslandNotifications.postLiveUpdate(app, 5)
        IslandNotifications.postClassic(app, 5)
        assertEquals(2, posted().size)
        IslandNotifications.cancelAll(app)
        assertTrue(posted().isEmpty())
    }

    @Test
    fun postingFailsWhenNotificationsAreOff() {
        shadowOf(nm).setNotificationsEnabled(false)
        assertFalse(IslandNotifications.postLiveUpdate(app, 5))
        assertTrue(posted().isEmpty())
    }

    @Test
    @Config(sdk = [36], qualifiers = "w411dp-h891dp-xxhdpi")
    fun probeScreenRenders() {
        ActivityScenario.launch(IslandProbeActivity::class.java).use {
            captureScreenRoboImage("build/outputs/roborazzi/island_probe.png")
        }
    }

    @Test
    @Config(sdk = [36], qualifiers = "w411dp-h891dp-xxhdpi")
    fun probeScreenRendersOnTheRainBackground() {
        // Chosen background "Rain": rain photo, streaks, drops on the glass.
        Backdrop.save(app, Backdrop.RAIN)
        ActivityScenario.launch(IslandProbeActivity::class.java).use {
            captureScreenRoboImage("build/outputs/roborazzi/island_probe_rain.png")
        }
    }
}
