package com.aizen.glassclock.ui.sky

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.util.Calendar

/** The background choice: saved between launches, and Auto following the time of day. */
@RunWith(AndroidJUnit4::class)
class BackdropTest {

    private fun today(hour: Int, minute: Int = 0) = Calendar.getInstance().apply {
        set(Calendar.HOUR_OF_DAY, hour)
        set(Calendar.MINUTE, minute)
        set(Calendar.SECOND, 0)
    }.timeInMillis

    @Test
    fun choiceIsSavedAndAutoIsTheDefault() {
        val app: Application = ApplicationProvider.getApplicationContext()
        assertEquals(Backdrop.AUTO, Backdrop.load(app))
        Backdrop.save(app, Backdrop.STORM)
        assertEquals(Backdrop.STORM, Backdrop.load(app))
    }

    @Test
    fun autoIsDayAtNoonGoldenAtDuskNightAtMidnight() {
        assertEquals(0f, Backdrop.AUTO.scene(today(12)).time.night)
        assertTrue(Backdrop.AUTO.scene(today(19)).time.golden > 0.9f)
        assertEquals(1f, Backdrop.AUTO.scene(today(23, 30)).time.night)
    }

    @Test
    fun onlyRainyBackgroundsWetTheGlass() {
        assertTrue(Backdrop.RAIN.scene().rain > 0f)
        assertTrue(Backdrop.STORM.scene().rain > 0f)
        assertEquals(0f, Backdrop.SNOW.scene().rain)
        assertEquals(0f, Backdrop.CLEAR_DAY.scene().rain)
    }
}
