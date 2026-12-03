package com.aizen.glassclock

import android.content.Context

/** Per-widget look, stored by appWidgetId. Defaults reproduce the original design. */
data class WidgetConfig(
    /** Index into [ACCENTS]. */
    val accent: Int = 0,
    /** Card opacity in percent (40–90). */
    val opacity: Int = DEFAULT_OPACITY,
) {
    val accentColor: Int get() = ACCENTS[accent.coerceIn(ACCENTS.indices)]

    /** Card fill: the original #1C1E24 at the chosen opacity. */
    val cardColor: Int get() = (opacity * 255 / 100 shl 24) or 0x1C1E24

    companion object {
        const val DEFAULT_OPACITY = 65 // ≈ the original #A6 alpha
        const val MIN_OPACITY = 40
        const val MAX_OPACITY = 90

        /** Amber (original), cyan, pink, green, white. */
        val ACCENTS = intArrayOf(
            0xFFFFC85A.toInt(), 0xFF5AD2FF.toInt(), 0xFFFF7AA8.toInt(),
            0xFF7BE08A.toInt(), 0xFFFFFFFF.toInt(),
        )

        private const val FILE = "widget_config"
        private fun sp(c: Context) = c.getSharedPreferences(FILE, Context.MODE_PRIVATE)

        fun load(c: Context, id: Int): WidgetConfig {
            val s = sp(c)
            return WidgetConfig(
                accent = s.getInt("w${id}_accent", 0),
                opacity = s.getInt("w${id}_opacity", DEFAULT_OPACITY),
            )
        }

        fun save(c: Context, id: Int, cfg: WidgetConfig) {
            sp(c).edit()
                .putInt("w${id}_accent", cfg.accent)
                .putInt("w${id}_opacity", cfg.opacity)
                .apply()
        }

        fun delete(c: Context, id: Int) {
            val s = sp(c)
            val e = s.edit()
            s.all.keys.filter { it.startsWith("w${id}_") }.forEach { e.remove(it) }
            e.apply()
        }
    }
}
