package com.aizen.glassweather.ui.components

import android.content.Context
import com.aizen.glassweather.R
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale

object Format {
    /** "just now", "12 min ago", "3 h ago". */
    fun ago(c: Context, ms: Long, now: Long = System.currentTimeMillis()): String {
        val min = ((now - ms) / 60_000L).toInt()
        return when {
            min < 2 -> c.getString(R.string.just_now)
            min < 60 -> c.getString(R.string.minutes_ago, min)
            else -> c.getString(R.string.hours_ago, min / 60)
        }
    }

    /** "Today", "Tomorrow", then "Sat 7". */
    fun dayLabel(c: Context, date: LocalDate, today: LocalDate): String = when (date) {
        today -> c.getString(R.string.today)
        today.plusDays(1) -> c.getString(R.string.tomorrow)
        else -> date.format(DateTimeFormatter.ofPattern("EEE d", Locale.getDefault())).replaceFirstChar { it.titlecase() }
    }

    fun weekday(date: LocalDate): String =
        date.dayOfWeek.getDisplayName(TextStyle.FULL, Locale.getDefault()).replaceFirstChar { it.titlecase() }

    val french: Boolean get() = Locale.getDefault().language == "fr"
}
