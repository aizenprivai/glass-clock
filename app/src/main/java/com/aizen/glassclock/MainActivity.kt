package com.aizen.glassclock

import android.Manifest
import android.app.Activity
import android.app.AlertDialog
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import android.view.View
import android.widget.Button
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.Switch
import android.widget.TextView
import android.widget.Toast
import androidx.lifecycle.Observer
import androidx.work.WorkInfo
import androidx.work.WorkManager
import java.util.Locale
import kotlin.concurrent.thread

/** Minimal settings screen: live preview, "add widget", weather location (auto or manual). */
class MainActivity : Activity() {

    private lateinit var preview: FrameLayout
    private lateinit var lat: EditText
    private lateinit var lon: EditText
    private lateinit var status: TextView
    private lateinit var auto: Switch
    private lateinit var autoStatus: TextView

    private val weatherLive by lazy {
        WorkManager.getInstance(this).getWorkInfosForUniqueWorkLiveData(WeatherWorker.NOW)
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
        auto = findViewById(R.id.auto)
        autoStatus = findViewById(R.id.auto_status)

        findViewById<TextView>(R.id.version).text = getString(
            R.string.main_version, packageManager.getPackageInfo(packageName, 0).versionName
        )

        if (!Prefs.isAuto(this)) fillFields()
        checkForUpdate()

        findViewById<Button>(R.id.add_widget).setOnClickListener { pinWidget() }
        findViewById<Button>(R.id.island_probe).setOnClickListener {
            startActivity(Intent(this, com.aizen.glassclock.island.IslandProbeActivity::class.java))
        }
        if (intent.getBooleanExtra(EXTRA_ASK_CALENDAR, false)) askCalendar()
        findViewById<Button>(R.id.customize).setOnClickListener { customize() }
        findViewById<Button>(R.id.add_agenda).setOnClickListener {
            pinWidget(AgendaWidget::class.java)
            askCalendar()
        }
        findViewById<Button>(R.id.forecast).setOnClickListener {
            startActivity(Intent(this, ForecastActivity::class.java))
        }
        findViewById<Button>(R.id.save).setOnClickListener { saveLocation() }
        findViewById<Button>(R.id.clear).setOnClickListener {
            Prefs.clearLocation(this)
            WeatherWorker.cancel(this)
            lat.text.clear(); lon.text.clear()
            refresh()
        }
        auto.setOnClickListener {
            if (auto.isChecked) enableAuto() else {
                Prefs.setAuto(this, false)
                fillFields()
                refresh()
            }
        }
        val rain = findViewById<Switch>(R.id.rain_alert)
        rain.isChecked = Prefs.rainAlert(this) && RainSoon.canNotify(this)
        rain.setOnClickListener {
            if (!rain.isChecked) Prefs.setRainAlert(this, false)
            else if (RainSoon.canNotify(this)) Prefs.setRainAlert(this, true)
            else requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), REQ_NOTIF)
        }

        autoStatus.setOnClickListener {
            if (Prefs.isAuto(this) && !Locator.hasBackground(this)) askBackground()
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
        // While we're in the foreground the location is always readable: grab a fresh fix.
        if (Prefs.isAuto(this) && Locator.hasPermission(this)) WeatherWorker.schedule(this, refreshNow = true)
        refresh()
    }

    private fun enableAuto() {
        if (Locator.hasPermission(this)) {
            onAutoGranted()
        } else {
            requestPermissions(arrayOf(Manifest.permission.ACCESS_COARSE_LOCATION), REQ_FG)
        }
    }

    override fun onRequestPermissionsResult(code: Int, perms: Array<out String>, results: IntArray) {
        super.onRequestPermissionsResult(code, perms, results)
        val granted = results.isNotEmpty() && results[0] == PackageManager.PERMISSION_GRANTED
        when (code) {
            REQ_FG -> if (granted) onAutoGranted() else {
                auto.isChecked = false
                Toast.makeText(this, R.string.main_auto_denied, Toast.LENGTH_SHORT).show()
            }
            REQ_BG -> refresh()
            REQ_CAL -> if (granted) {
                AgendaWorker.arm(this)
                WidgetUpdater.updateAll(this)
            } else {
                Toast.makeText(this, R.string.cfg_calendar_denied, Toast.LENGTH_LONG).show()
            }
            REQ_NOTIF -> {
                Prefs.setRainAlert(this, granted)
                findViewById<Switch>(R.id.rain_alert).isChecked = granted
                if (!granted) Toast.makeText(this, R.string.main_rain_denied, Toast.LENGTH_LONG).show()
            }
        }
    }

    private fun onAutoGranted() {
        Prefs.setAuto(this, true)
        WeatherWorker.schedule(this, refreshNow = true)
        refresh()
        if (!Locator.hasBackground(this)) askBackground()
    }

    /** Android 11+ only grants "all the time" from its own settings page; explain first. */
    private fun askBackground() {
        AlertDialog.Builder(this)
            .setTitle(R.string.main_bg_title)
            .setMessage(R.string.main_bg_msg)
            .setPositiveButton(R.string.main_bg_go) { _, _ ->
                requestPermissions(arrayOf(Manifest.permission.ACCESS_BACKGROUND_LOCATION), REQ_BG)
            }
            .setNegativeButton(R.string.main_bg_later, null)
            .show()
    }

    private fun fillFields() {
        Prefs.location(this)?.let { (la, lo) ->
            lat.setText(String.format(Locale.US, "%.4f", la))
            lon.setText(String.format(Locale.US, "%.4f", lo))
        }
    }

    private fun refresh() {
        WidgetUpdater.updateAll(this)
        preview.removeAllViews()
        val cfg = widgetIds().firstOrNull()?.let { WidgetConfig.load(this, it) } ?: WidgetConfig()
        val v = WidgetUpdater.build(this, R.layout.widget_glass_clock, cfg).apply(this, preview)
        preview.addView(v, FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))

        val isAuto = Prefs.isAuto(this) && Locator.hasPermission(this)
        if (Prefs.isAuto(this) && !isAuto) Prefs.setAuto(this, false) // permission revoked in settings
        auto.isChecked = isAuto
        lat.isEnabled = !isAuto
        lon.isEnabled = !isAuto
        findViewById<Button>(R.id.save).isEnabled = !isAuto
        autoStatus.text = getString(
            when {
                !isAuto -> R.string.main_auto_desc
                Locator.hasBackground(this) -> R.string.main_auto_bg_ok
                else -> R.string.main_auto_fg_only
            }
        )

        val wx = Prefs.forecast(this)?.current
        status.text = when {
            !Prefs.weatherEnabled(this) -> getString(R.string.main_weather_off)
            wx != null -> getString(
                R.string.main_weather_now,
                "${Math.round(wx.temperature)}° · ${getString(Wmo.label(wx.code))}"
            ) + (Prefs.location(this)?.let { (la, lo) ->
                String.format(Locale.US, "  (%.2f, %.2f)", la, lo)
            } ?: "")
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
        Prefs.setAuto(this, false)
        Prefs.setLocation(this, la, lo)
        WeatherWorker.schedule(this, refreshNow = true)
        Toast.makeText(this, R.string.main_saved, Toast.LENGTH_SHORT).show()
        refresh()
    }

    /** Background thread; shows a banner only if a newer release exists. */
    private fun checkForUpdate() {
        val code = packageManager.getPackageInfo(packageName, 0).longVersionCode
        thread {
            val u = UpdateCheck.check(this, code) ?: return@thread
            runOnUiThread {
                if (isDestroyed) return@runOnUiThread
                findViewById<Button>(R.id.update_banner).apply {
                    text = getString(R.string.update_available, u.version)
                    visibility = View.VISIBLE
                    setOnClickListener { startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(u.url))) }
                }
            }
        }
    }

    private fun widgetIds(): IntArray = AppWidgetManager.getInstance(this)
        .getAppWidgetIds(ComponentName(this, GlassClockWidget::class.java))

    /** HyperOS may not offer "customize" on long-press, so settings are reachable from here too. */
    private fun customize() {
        val ids = widgetIds()
        when (ids.size) {
            0 -> Toast.makeText(this, R.string.main_no_widget, Toast.LENGTH_SHORT).show()
            1 -> openConfig(ids[0])
            else -> AlertDialog.Builder(this)
                .setTitle(R.string.main_pick_widget)
                .setItems(Array(ids.size) { getString(R.string.main_widget_n, it + 1) }) { _, i -> openConfig(ids[i]) }
                .show()
        }
    }

    private fun openConfig(id: Int) {
        startActivity(Intent(this, ConfigActivity::class.java).putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id))
    }

    /** The agenda widget's "allow" message opens the app with [EXTRA_ASK_CALENDAR]. */
    private fun askCalendar() {
        if (!InfoRows.hasCalendar(this)) requestPermissions(arrayOf(Manifest.permission.READ_CALENDAR), REQ_CAL)
    }

    private fun pinWidget(provider: Class<*> = GlassClockWidget::class.java) {
        val awm = getSystemService(AppWidgetManager::class.java)
        if (awm != null && awm.isRequestPinAppWidgetSupported) {
            awm.requestPinAppWidget(ComponentName(this, provider), null, null)
        } else {
            Toast.makeText(this, R.string.main_add_unsupported, Toast.LENGTH_LONG).show()
        }
    }

    companion object {
        /** Set by the agenda widget when calendar access is missing. */
        const val EXTRA_ASK_CALENDAR = "ask_calendar"
        private const val REQ_FG = 1
        private const val REQ_BG = 2
        private const val REQ_NOTIF = 3
        private const val REQ_CAL = 4
    }
}
