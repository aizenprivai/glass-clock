package com.aizen.glassclock

import android.app.Activity
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.os.Bundle
import android.widget.Button
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.TextView
import android.widget.Toast
import androidx.lifecycle.Observer
import androidx.work.WorkInfo
import androidx.work.WorkManager
import java.util.Locale

/** Minimal settings screen: live preview, "add widget", weather coordinates. */
class MainActivity : Activity() {

    private lateinit var preview: FrameLayout
    private lateinit var lat: EditText
    private lateinit var lon: EditText
    private lateinit var status: TextView

    private val weatherLive by lazy {
        WorkManager.getInstance(this).getWorkInfosForUniqueWorkLiveData("weather_now")
    }
    private val weatherObserver = Observer<List<WorkInfo>> { infos ->
        if (infos.any { it.state == WorkInfo.State.SUCCEEDED }) refresh()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)
        preview = findViewById(R.id.preview_frame)
        lat = findViewById(R.id.lat)
        lon = findViewById(R.id.lon)
        status = findViewById(R.id.status)

        Prefs.location(this)?.let { (la, lo) ->
            lat.setText(String.format(Locale.US, "%.4f", la))
            lon.setText(String.format(Locale.US, "%.4f", lo))
        }

        findViewById<Button>(R.id.add_widget).setOnClickListener { pinWidget() }
        findViewById<Button>(R.id.save).setOnClickListener { saveLocation() }
        findViewById<Button>(R.id.clear).setOnClickListener {
            Prefs.clearLocation(this)
            WeatherWorker.cancel(this)
            lat.text.clear(); lon.text.clear()
            refresh()
        }

        // Redraw when a weather fetch triggered from here finishes.
        weatherLive.observeForever(weatherObserver)
    }

    override fun onDestroy() {
        weatherLive.removeObserver(weatherObserver)
        super.onDestroy()
    }

    override fun onResume() {
        super.onResume()
        refresh()
    }

    private fun refresh() {
        WidgetUpdater.updateAll(this)
        preview.removeAllViews()
        val v = WidgetUpdater.build(this).apply(this, preview)
        preview.addView(v, FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))

        val wx = Prefs.weather(this)
        status.text = when {
            !Prefs.hasLocation(this) -> getString(R.string.main_weather_off)
            wx != null -> getString(
                R.string.main_weather_now,
                "${Math.round(wx.temperature)}° · ${getString(Wmo.label(wx.code))}"
            )
            else -> getString(R.string.main_saved)
        }
    }

    private fun saveLocation() {
        val la = lat.text.toString().replace(',', '.').trim().toDoubleOrNull()
        val lo = lon.text.toString().replace(',', '.').trim().toDoubleOrNull()
        if (la == null || lo == null || la !in -90.0..90.0 || lo !in -180.0..180.0) {
            Toast.makeText(this, R.string.main_invalid, Toast.LENGTH_SHORT).show()
            return
        }
        Prefs.setLocation(this, la, lo)
        WeatherWorker.schedule(this, refreshNow = true)
        Toast.makeText(this, R.string.main_saved, Toast.LENGTH_SHORT).show()
        refresh()
    }

    private fun pinWidget() {
        val awm = getSystemService(AppWidgetManager::class.java)
        if (awm != null && awm.isRequestPinAppWidgetSupported) {
            awm.requestPinAppWidget(ComponentName(this, GlassClockWidget::class.java), null, null)
        } else {
            Toast.makeText(this, R.string.main_add_unsupported, Toast.LENGTH_LONG).show()
        }
    }
}
