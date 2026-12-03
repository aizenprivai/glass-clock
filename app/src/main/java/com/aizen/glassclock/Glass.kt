package com.aizen.glassclock

import android.view.View
import android.widget.RemoteViews
import java.time.LocalTime

/**
 * The stylised glass overlay (ids `glass` and `glass2`, present in every widget layout).
 *
 * - Strength: off / subtle / normal / strong ([WidgetConfig.glass]). "Strong" shows a second
 *   copy of the overlay on top of the first, since image alpha can only make it weaker.
 * - Light direction: fixed top-left, or following the time of day ([WidgetConfig.followSun]):
 *   left in the morning, top at midday, right in the evening, dimmer at night. The 15-min tick
 *   redraws the widgets, so the light moves on its own.
 */
object Glass {

    const val OFF = 0
    const val SUBTLE = 1
    const val NORMAL = 2
    const val STRONG = 3

    fun apply(v: RemoteViews, cfg: WidgetConfig, p: WidgetConfig.Palette, now: LocalTime = LocalTime.now()) {
        if (cfg.glass <= OFF) {
            v.setViewVisibility(R.id.glass, View.GONE)
            v.setViewVisibility(R.id.glass2, View.GONE)
            return
        }
        val (drawable, light) = if (cfg.followSun) bySun(now.hour) else R.drawable.glass_overlay_left to 1f
        val base = p.glass * light
        v.setViewVisibility(R.id.glass, View.VISIBLE)
        v.setImageViewResource(R.id.glass, drawable)
        v.setInt(R.id.glass, "setImageAlpha", (base * if (cfg.glass == SUBTLE) 0.5f else 1f).toInt())
        if (cfg.glass >= STRONG) {
            v.setViewVisibility(R.id.glass2, View.VISIBLE)
            v.setImageViewResource(R.id.glass2, drawable)
            v.setInt(R.id.glass2, "setImageAlpha", (base * 0.6f).toInt())
        } else {
            v.setViewVisibility(R.id.glass2, View.GONE)
        }
    }

    /** Overlay variant and light strength for an hour of the day. */
    fun bySun(hour: Int): Pair<Int, Float> = when (hour) {
        in 6..10 -> R.drawable.glass_overlay_left to 1f
        in 11..14 -> R.drawable.glass_overlay_top to 1f
        in 15..20 -> R.drawable.glass_overlay_right to 1f
        else -> R.drawable.glass_overlay_top to 0.6f // night: soft moonlight from above
    }
}
