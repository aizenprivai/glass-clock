package com.aizen.glassclock

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.location.Geocoder
import android.os.Bundle
import android.text.format.DateFormat
import android.view.Gravity
import android.view.View
import android.widget.Button
import android.widget.HorizontalScrollView
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.lifecycle.Observer
import androidx.work.WorkInfo
import androidx.work.WorkManager
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale
import kotlin.concurrent.thread

/** Full forecast: now, next 12 hours, next 7 days. Opened by tapping the widget's weather row. */
class ForecastActivity : Activity() {

    private lateinit var root: LinearLayout

    private val live by lazy { WorkManager.getInstance(this).getWorkInfosForUniqueWorkLiveData(WeatherWorker.NOW) }
    private val observer = Observer<List<WorkInfo>> { infos ->
        if (infos.any { it.state == WorkInfo.State.SUCCEEDED }) render()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            val d = resources.displayMetrics.density
            setPadding((20 * d).toInt(), (20 * d).toInt(), (20 * d).toInt(), (28 * d).toInt())
        }
        setContentView(ScrollView(this).apply { addView(root) })
        live.observeForever(observer)
    }

    override fun onResume() {
        super.onResume()
        render()
        // Opening the screen is a good moment for fresh data (foreground: location is readable too).
        if (System.currentTimeMillis() - Prefs.lastFetch(this) > 10 * 60_000L) {
            WeatherWorker.schedule(this, refreshNow = true)
        }
    }

    override fun onDestroy() {
        live.removeObserver(observer)
        super.onDestroy()
    }

    private fun render() {
        root.removeAllViews()
        ForecastScreen(this).fill(root, Prefs.forecast(this), Prefs.weatherEnabled(this), ::cityName)
    }

    /** Reverse-geocodes the weather location (platform Geocoder, off the main thread, cached). */
    private fun cityName(done: (String?) -> Unit) {
        val (lat, lon) = Prefs.location(this) ?: return done(null)
        Prefs.cachedCity(this, lat, lon)?.let { return done(it) }
        if (!Geocoder.isPresent()) return done(null)
        thread {
            val name = try {
                @Suppress("DEPRECATION")
                Geocoder(this, Locale.getDefault()).getFromLocation(lat, lon, 1)?.firstOrNull()
                    ?.let { it.locality ?: it.subAdminArea ?: it.adminArea }
            } catch (e: Exception) {
                null
            }
            if (name != null) Prefs.cacheCity(this, lat, lon, name)
            runOnUiThread { if (!isDestroyed) done(name) }
        }
    }

}

/** Builds the forecast UI into a container; separate from the activity so it can be previewed. */
class ForecastScreen(private val c: Context) {
    private val d = c.resources.displayMetrics.density

    fun fill(root: LinearLayout, f: Forecast?, enabled: Boolean, cityName: ((String?) -> Unit) -> Unit) {
        if (!enabled || f == null) {
            root.addView(text(c.getString(R.string.fc_empty), 16f, R.color.text_secondary))
            root.addView(Button(c).apply {
                text = c.getString(R.string.fc_settings)
                setOnClickListener { c.startActivity(Intent(c, MainActivity::class.java)) }
            }, LinearLayout.LayoutParams(-1, dp(52)).apply { topMargin = dp(16) })
            return
        }
        val zone = ZoneId.systemDefault()
        val hourFmt = DateTimeFormatter.ofPattern(if (DateFormat.is24HourFormat(c)) "HH:mm" else "h a")

        // Header: place + last update
        val place = text("", 22f, R.color.text_primary, R.font.inter_bold)
        root.addView(place)
        cityName { place.text = it ?: c.getString(R.string.fc_title) }
        root.addView(text(c.getString(R.string.fc_updated,
            Instant.ofEpochMilli(f.fetchedAt).atZone(zone).format(DateTimeFormatter.ofPattern(
                if (DateFormat.is24HourFormat(c)) "HH:mm" else "h:mm a"))), 13f, R.color.text_secondary))

        // Now
        val now = row(Gravity.CENTER_VERTICAL).apply { setPadding(0, dp(18), 0, dp(6)) }
        now.addView(icon(Wmo.icon(f.current.code, f.current.isDay), 56))
        now.addView(text("${Math.round(f.current.temperature)}°", 64f, R.color.text_primary, R.font.inter_bold).apply {
            setPadding(dp(14), 0, dp(14), 0)
        })
        val nowText = LinearLayout(c).apply { orientation = LinearLayout.VERTICAL }
        nowText.addView(text(RainSoon.label(c, f) ?: c.getString(Wmo.label(f.current.code)), 17f, R.color.text_primary, R.font.inter_semibold))
        f.today()?.let { nowText.addView(text("${Math.round(it.min)}° / ${Math.round(it.max)}°", 15f, R.color.text_secondary)) }
        now.addView(nowText)
        root.addView(now)

        // Next 12 hours
        root.addView(header(c.getString(R.string.fc_hours)))
        val hours = row(Gravity.TOP).apply { setPadding(dp(6), 0, dp(6), 0) }
        f.upcomingHours().take(12).forEachIndexed { i, h ->
            val col = LinearLayout(c).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER_HORIZONTAL
                setPadding(0, dp(8), 0, dp(8))
            }
            val centered = { v: TextView -> v.apply { gravity = Gravity.CENTER; maxLines = 1 } }
            col.addView(centered(text(if (i == 0) c.getString(R.string.fc_now) else Instant.ofEpochMilli(h.time).atZone(zone).format(hourFmt), 13f, R.color.text_secondary)), LinearLayout.LayoutParams(-1, -2))
            col.addView(icon(Wmo.icon(h.code, h.isDay), 26, marginV = 6))
            col.addView(centered(text("${Math.round(h.temperature)}°", 16f, R.color.text_primary, R.font.inter_semibold)), LinearLayout.LayoutParams(-1, -2))
            col.addView(centered(text(if (h.rainChance >= 10) "${h.rainChance}%" else " ", 12f, R.color.rain)), LinearLayout.LayoutParams(-1, -2))
            hours.addView(col, LinearLayout.LayoutParams(dp(62), -2))
        }
        root.addView(HorizontalScrollView(c).apply {
            isHorizontalScrollBarEnabled = false
            background = c.getDrawable(R.drawable.field_bg)
            addView(hours)
        }, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(8) })

        // Next 7 days
        root.addView(header(c.getString(R.string.fc_days)))
        val days = LinearLayout(c).apply {
            orientation = LinearLayout.VERTICAL
            background = c.getDrawable(R.drawable.field_bg)
            setPadding(dp(14), dp(4), dp(14), dp(4))
        }
        val today = LocalDate.now()
        for (day in f.daily) {
            val date = Instant.ofEpochMilli(day.time).atZone(zone).toLocalDate()
            if (date.isBefore(today)) continue
            val r = row(Gravity.CENTER_VERTICAL).apply { setPadding(0, dp(10), 0, dp(10)) }
            val name = if (date == today) c.getString(R.string.fc_today)
                else date.dayOfWeek.getDisplayName(TextStyle.FULL, Locale.getDefault()).replaceFirstChar { it.titlecase() }
            r.addView(text(name, 16f, R.color.text_primary), LinearLayout.LayoutParams(0, -2, 1f))
            r.addView(text(if (day.rainChance >= 10) "${day.rainChance}%" else "", 13f, R.color.rain).apply {
                gravity = Gravity.END
            }, LinearLayout.LayoutParams(dp(44), -2))
            r.addView(icon(Wmo.icon(day.code), 24, marginH = 10))
            r.addView(text("${Math.round(day.min)}°", 16f, R.color.text_secondary).apply { gravity = Gravity.END },
                LinearLayout.LayoutParams(dp(44), -2))
            r.addView(text("${Math.round(day.max)}°", 16f, R.color.text_primary, R.font.inter_semibold).apply { gravity = Gravity.END },
                LinearLayout.LayoutParams(dp(44), -2))
            days.addView(r)
        }
        root.addView(days, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(8) })

        root.addView(text(c.getString(R.string.fc_source), 11f, R.color.text_secondary).apply {
            setPadding(0, dp(18), 0, 0)
        })
    }

    private fun dp(v: Int) = (v * d).toInt()

    private fun row(gravity: Int) = LinearLayout(c).apply {
        orientation = LinearLayout.HORIZONTAL
        this.gravity = gravity
    }

    private fun text(s: String, sp: Float, color: Int, font: Int = R.font.inter_medium) = TextView(c).apply {
        text = s
        textSize = sp
        setTextColor(c.getColor(color))
        typeface = c.resources.getFont(font)
        includeFontPadding = false
        setPadding(0, dp(2), 0, dp(2))
    }

    private fun header(s: String) = text(s.uppercase(Locale.getDefault()), 12f, R.color.amber, R.font.inter_semibold).apply {
        setPadding(0, dp(22), 0, 0)
    }

    private fun icon(res: Int, sizeDp: Int, marginH: Int = 0, marginV: Int = 0): View = ImageView(c).apply {
        setImageResource(res)
        layoutParams = LinearLayout.LayoutParams(dp(sizeDp), dp(sizeDp)).apply {
            setMargins(dp(marginH), dp(marginV), dp(marginH), dp(marginV))
        }
    }
}
