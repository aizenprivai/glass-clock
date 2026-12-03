package com.aizen.glassclock

import android.app.Activity
import android.appwidget.AppWidgetManager
import android.content.Intent
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.view.View
import android.widget.Button
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.SeekBar
import android.widget.TextView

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

        buildSwatches()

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
        swatches.forEachIndexed { i, v ->
            v.background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(v.tag as Int)
                if (i == cfg.accent) setStroke((3 * d).toInt(), 0xFFFFFFFF.toInt())
            }
        }
        opacityLabel.text = getString(R.string.cfg_opacity, cfg.opacity)
        preview.removeAllViews()
        preview.addView(
            WidgetUpdater.build(this, R.layout.widget_glass_clock, cfg).apply(this, preview),
            FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT)
        )
    }

    private fun resultIntent() = Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, widgetId)
}
