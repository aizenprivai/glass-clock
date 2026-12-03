package com.aizen.glassclock

import android.Manifest
import android.app.Activity
import android.appwidget.AppWidgetManager
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.view.View
import android.widget.AdapterView
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.RadioGroup
import android.widget.SeekBar
import android.widget.Spinner
import android.widget.Switch
import android.widget.TextView
import android.widget.Toast

/**
 * Per-widget settings. Opened by the launcher's "customize" action (reconfigurable widget)
 * or from [MainActivity]. Changes are previewed live and saved on "Done".
 */
class ConfigActivity : Activity() {

    private var widgetId = AppWidgetManager.INVALID_APPWIDGET_ID
    private lateinit var cfg: WidgetConfig
    private lateinit var preview: FrameLayout
    private lateinit var opacityLabel: TextView
    private val swatches = mutableListOf<View>()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        widgetId = intent.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID)
        if (widgetId == AppWidgetManager.INVALID_APPWIDGET_ID) {
            finish(); return
        }
        // configuration_optional: leaving without "Done" must keep the widget (defaults).
        setResult(RESULT_OK, resultIntent())
        setContentView(R.layout.activity_config)
        preview = findViewById(R.id.preview_frame)
        opacityLabel = findViewById(R.id.opacity_label)
        cfg = WidgetConfig.load(this, widgetId)

        buildTheme()
        buildSwatches()
        buildSlots()
        buildFormats()
        buildGlass()

        findViewById<SeekBar>(R.id.opacity).apply {
            max = WidgetConfig.MAX_OPACITY - WidgetConfig.MIN_OPACITY
            progress = cfg.opacity - WidgetConfig.MIN_OPACITY
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(s: SeekBar, p: Int, fromUser: Boolean) {
                    // 5 % steps
                    val value = WidgetConfig.MIN_OPACITY + (p + 2) / 5 * 5
                    if (value != cfg.opacity) { cfg = cfg.copy(opacity = value); refresh() }
                }
                override fun onStartTrackingTouch(s: SeekBar) {}
                override fun onStopTrackingTouch(s: SeekBar) {}
            })
        }

        findViewById<Button>(R.id.done).setOnClickListener {
            WidgetConfig.save(this, widgetId, cfg)
            WidgetUpdater.updateAll(this)
            setResult(RESULT_OK, resultIntent())
            finish()
        }
        refresh()
    }

    private fun buildSlots() {
        val container = findViewById<LinearLayout>(R.id.slots)
        val names = InfoRows.Type.entries.map { getString(it.title) }
        val d = resources.displayMetrics.density
        for (i in 0 until 3) {
            val label = TextView(this).apply {
                text = getString(R.string.cfg_row_n, i + 1)
                setTextColor(getColor(R.color.text_secondary))
                textSize = 13f
            }
            container.addView(label, LinearLayout.LayoutParams(-2, -2).apply { topMargin = (10 * d).toInt() })
            val spinner = Spinner(this).apply {
                background = getDrawable(R.drawable.field_bg)
                adapter = ArrayAdapter(this@ConfigActivity, android.R.layout.simple_spinner_dropdown_item, names)
                setSelection(cfg.slots[i].ordinal, false)
                onItemSelectedListener = onPick { pos ->
                    val type = InfoRows.Type.entries[pos]
                    if (type != cfg.slots[i]) {
                        cfg = cfg.copy(slots = cfg.slots.toMutableList().also { it[i] = type })
                        if (type == InfoRows.Type.CALENDAR && !InfoRows.hasCalendar(this@ConfigActivity)) {
                            requestPermissions(arrayOf(Manifest.permission.READ_CALENDAR), REQ_CALENDAR)
                        }
                        refresh()
                    }
                }
            }
            container.addView(spinner, LinearLayout.LayoutParams(-1, (48 * d).toInt()).apply { topMargin = (4 * d).toInt() })
        }
    }

    private fun buildTheme() {
        val group = findViewById<RadioGroup>(R.id.theme)
        val ids = intArrayOf(R.id.theme_dark, R.id.theme_light, R.id.theme_dynamic)
        group.check(ids[cfg.theme.ordinal])
        group.setOnCheckedChangeListener { _, checked ->
            cfg = cfg.copy(theme = WidgetConfig.Theme.entries[ids.indexOf(checked).coerceAtLeast(0)]); refresh()
        }
    }

    private fun buildGlass() {
        val group = findViewById<RadioGroup>(R.id.glass)
        val ids = intArrayOf(R.id.glass_off, R.id.glass_subtle, R.id.glass_normal, R.id.glass_strong)
        group.check(ids[cfg.glass.coerceIn(ids.indices)])
        group.setOnCheckedChangeListener { _, checked ->
            cfg = cfg.copy(glass = ids.indexOf(checked).coerceAtLeast(0)); refresh()
        }
        findViewById<Switch>(R.id.follow_sun).apply {
            isChecked = cfg.followSun
            setOnCheckedChangeListener { _, on -> cfg = cfg.copy(followSun = on); refresh() }
        }
    }

    private fun buildFormats() {
        val group = findViewById<RadioGroup>(R.id.time_format)
        val ids = intArrayOf(R.id.time_system, R.id.time_24, R.id.time_12)
        group.check(ids[cfg.timeFormat.coerceIn(0, 2)])
        group.setOnCheckedChangeListener { _, checked ->
            cfg = cfg.copy(timeFormat = ids.indexOf(checked).coerceAtLeast(0)); refresh()
        }

        // Each date format shown as today's date in that format.
        val today = java.time.LocalDate.now()
        val samples = WidgetConfig.DATE_FORMATS.map {
            today.format(java.time.format.DateTimeFormatter.ofPattern(it, java.util.Locale.getDefault()))
        }
        findViewById<Spinner>(R.id.date_format).apply {
            adapter = ArrayAdapter(this@ConfigActivity, android.R.layout.simple_spinner_dropdown_item, samples)
            setSelection(cfg.dateFormat, false)
            onItemSelectedListener = onPick { pos ->
                if (pos != cfg.dateFormat) { cfg = cfg.copy(dateFormat = pos); refresh() }
            }
        }
    }

    private fun onPick(f: (Int) -> Unit) = object : AdapterView.OnItemSelectedListener {
        override fun onItemSelected(p: AdapterView<*>?, v: View?, pos: Int, id: Long) = f(pos)
        override fun onNothingSelected(p: AdapterView<*>?) {}
    }

    override fun onRequestPermissionsResult(code: Int, perms: Array<out String>, results: IntArray) {
        super.onRequestPermissionsResult(code, perms, results)
        if (code == REQ_CALENDAR) {
            if (results.firstOrNull() != PackageManager.PERMISSION_GRANTED) {
                Toast.makeText(this, R.string.cfg_calendar_denied, Toast.LENGTH_LONG).show()
            }
            refresh()
        }
    }

    private fun buildSwatches() {
        val row = findViewById<LinearLayout>(R.id.accents)
        val d = resources.displayMetrics.density
        WidgetConfig.ACCENTS.forEachIndexed { i, color ->
            val v = View(this)
            v.contentDescription = "accent $i"
            v.setOnClickListener { cfg = cfg.copy(accent = i); refresh() }
            row.addView(v, LinearLayout.LayoutParams((40 * d).toInt(), (40 * d).toInt()).apply {
                marginEnd = (14 * d).toInt()
            })
            v.tag = color
            swatches += v
        }
    }

    private fun refresh() {
        val d = resources.displayMetrics.density
        // Material You picks the accent itself: swatches are shown dimmed and inactive.
        val dynamic = cfg.theme == WidgetConfig.Theme.DYNAMIC
        swatches.forEachIndexed { i, v ->
            v.background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(v.tag as Int)
                if (i == cfg.accent && !dynamic) setStroke((3 * d).toInt(), 0xFFFFFFFF.toInt())
            }
            v.alpha = if (dynamic) 0.25f else 1f
            v.isEnabled = !dynamic
        }
        opacityLabel.text = getString(R.string.cfg_opacity, cfg.opacity)
        preview.removeAllViews()
        preview.addView(
            WidgetUpdater.build(this, R.layout.widget_glass_clock, cfg).apply(this, preview),
            FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT)
        )
    }

    private companion object {
        const val REQ_CALENDAR = 1
    }

    private fun resultIntent() = Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, widgetId)
}
