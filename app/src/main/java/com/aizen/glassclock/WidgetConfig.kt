package com.aizen.glassclock

import android.content.Context

/** Per-widget look, stored by appWidgetId. Defaults reproduce the original design. */
data class WidgetConfig(
    /** Index into [ACCENTS]. */
    val accent: Int = 0,
    /** Card opacity in percent (40–90). */
    val opacity: Int = DEFAULT_OPACITY,
    /** What each right-column slot shows (slot 1 is also the only row in 4×1 / 2×2). */
    val slots: List<InfoRows.Type> = DEFAULT_SLOTS,
    /** 0 = follow the system, 1 = 24 h, 2 = 12 h. */
    val timeFormat: Int = 0,
    /** Index into [DATE_FORMATS]. */
    val dateFormat: Int = 0,
) {
    /** Whether times on this widget (clock, alarm, events…) use 24 h. */
    fun is24h(c: Context) = when (timeFormat) {
        1 -> true
        2 -> false
        else -> android.text.format.DateFormat.is24HourFormat(c)
    }

    val datePattern: String get() = DATE_FORMATS[dateFormat.coerceIn(DATE_FORMATS.indices)]

    val accentColor: Int get() = ACCENTS[accent.coerceIn(ACCENTS.indices)]

    /** Card fill: the original #1C1E24 at the chosen opacity. */
    val cardColor: Int get() = (opacity * 255 / 100 shl 24) or 0x1C1E24

    companion object {
        const val DEFAULT_OPACITY = 65 // ≈ the original #A6 alpha
        val DEFAULT_SLOTS = listOf(InfoRows.Type.WEATHER, InfoRows.Type.ALARM, InfoRows.Type.BATTERY)
        val DATE_FORMATS = arrayOf("d MMMM", "EEE d MMM", "d MMM yyyy", "dd/MM")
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
                slots = DEFAULT_SLOTS.mapIndexed { i, def ->
                    InfoRows.Type.entries.getOrNull(s.getInt("w${id}_slot$i", def.ordinal)) ?: def
                },
                timeFormat = s.getInt("w${id}_time", 0),
                dateFormat = s.getInt("w${id}_date", 0),
            )
        }

        fun save(c: Context, id: Int, cfg: WidgetConfig) {
            sp(c).edit()
                .putInt("w${id}_accent", cfg.accent)
                .putInt("w${id}_opacity", cfg.opacity)
                .putInt("w${id}_slot0", cfg.slots[0].ordinal)
                .putInt("w${id}_slot1", cfg.slots[1].ordinal)
                .putInt("w${id}_slot2", cfg.slots[2].ordinal)
                .putInt("w${id}_time", cfg.timeFormat)
                .putInt("w${id}_date", cfg.dateFormat)
                .apply()
        }

        /** Any widget showing the calendar? (decides whether we ever query it). */
        fun anyUses(c: Context, ids: IntArray, type: InfoRows.Type) = ids.any { type in load(c, it).slots }

        fun delete(c: Context, id: Int) {
            val s = sp(c)
            val e = s.edit()
            s.all.keys.filter { it.startsWith("w${id}_") }.forEach { e.remove(it) }
            e.apply()
        }
    }
}
