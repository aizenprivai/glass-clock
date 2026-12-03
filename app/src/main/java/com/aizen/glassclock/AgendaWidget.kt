package com.aizen.glassclock

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.ContentUris
import android.content.Context
import android.content.Intent
import android.content.res.ColorStateList
import android.os.Bundle
import android.provider.CalendarContract
import android.util.SizeF
import android.view.View
import android.widget.RemoteViews
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

/**
 * Agenda widget: the next events of the coming 7 days on the clock's glass card.
 * Shows as many rows as the widget is tall (responsive layouts, same view ids), and
 * borrows the first clock widget's look like [WeatherWidget].
 * Kept fresh by the 15-min tick, the midnight alarm and [AgendaWorker] (calendar changes).
 */
class AgendaWidget : AppWidgetProvider() {

    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        update(context, manager, ids)
        WidgetUpdater.scheduleTicks(context)
        AgendaWorker.arm(context)
    }

    override fun onAppWidgetOptionsChanged(context: Context, manager: AppWidgetManager, id: Int, options: Bundle) {
        update(context, manager, intArrayOf(id))
    }

    override fun onEnabled(context: Context) {
        WidgetUpdater.scheduleTicks(context)
        AgendaWorker.arm(context)
    }

    override fun onDisabled(context: Context) {
        AgendaWorker.cancel(context)
        WidgetUpdater.stopIfNoWidgets(context)
    }

    /** One occurrence of an event. [begin]/[end] are UTC midnights for all-day events. */
    data class Event(
        val id: Long, val title: String, val begin: Long, val end: Long,
        val allDay: Boolean, val color: Int,
    ) {
        /** Local day the event shows under (all-day events are stored as UTC dates). */
        fun day(zone: ZoneId): LocalDate =
            if (allDay) Instant.ofEpochMilli(begin).atOffset(ZoneOffset.UTC).toLocalDate()
            else Instant.ofEpochMilli(begin).atZone(zone).toLocalDate()
    }

    companion object {
        private const val DAYS = 7
        private const val REQ_HEADER = 40
        private const val REQ_ROW = 41

        private val ROWS = arrayOf(
            intArrayOf(R.id.ag_row1, R.id.ag_row1_bar, R.id.ag_row1_title, R.id.ag_row1_when),
            intArrayOf(R.id.ag_row2, R.id.ag_row2_bar, R.id.ag_row2_title, R.id.ag_row2_when),
            intArrayOf(R.id.ag_row3, R.id.ag_row3_bar, R.id.ag_row3_title, R.id.ag_row3_when),
            intArrayOf(R.id.ag_row4, R.id.ag_row4_bar, R.id.ag_row4_title, R.id.ag_row4_when),
            intArrayOf(R.id.ag_row5, R.id.ag_row5_bar, R.id.ag_row5_title, R.id.ag_row5_when),
            intArrayOf(R.id.ag_row6, R.id.ag_row6_bar, R.id.ag_row6_title, R.id.ag_row6_when),
        )

        fun ids(c: Context): IntArray = AppWidgetManager.getInstance(c)
            .getAppWidgetIds(ComponentName(c, AgendaWidget::class.java))

        fun updateAll(c: Context) {
            val ids = ids(c)
            if (ids.isNotEmpty()) update(c, AppWidgetManager.getInstance(c), ids)
        }

        fun update(c: Context, manager: AppWidgetManager, ids: IntArray) {
            val events = if (InfoRows.hasCalendar(c)) query(c) else null
            // Rows per height (dp): ~66 dp of header/padding/"+N more", ~42 dp per row.
            // The launcher picks the largest entry that fits the widget.
            val views = RemoteViews(mapOf(
                SizeF(110f, 90f) to build(c, events, 1),
                SizeF(110f, 145f) to build(c, events, 2),
                SizeF(110f, 188f) to build(c, events, 3),
                SizeF(110f, 230f) to build(c, events, 4),
                SizeF(110f, 310f) to build(c, events, 6),
            ))
            ids.forEach { manager.updateAppWidget(it, views) }
        }

        /** Upcoming occurrences (ongoing included) of the next [DAYS] days, in display order. */
        fun query(c: Context): List<Event> {
            val now = System.currentTimeMillis()
            val zone = ZoneId.systemDefault()
            val today = LocalDate.now(zone)
            val uri = CalendarContract.Instances.CONTENT_URI.buildUpon()
                .appendPath((now - 86_400_000L).toString())   // all-day events start at UTC midnight
                .appendPath((now + DAYS * 86_400_000L).toString()).build()
            val proj = arrayOf(
                CalendarContract.Instances.EVENT_ID, CalendarContract.Instances.TITLE,
                CalendarContract.Instances.BEGIN, CalendarContract.Instances.END,
                CalendarContract.Instances.ALL_DAY, CalendarContract.Instances.DISPLAY_COLOR,
            )
            // Visible calendars only; skip invitations the user declined.
            val sel = "${CalendarContract.Instances.VISIBLE}=1 AND " +
                "${CalendarContract.Instances.SELF_ATTENDEE_STATUS}!=${CalendarContract.Attendees.ATTENDEE_STATUS_DECLINED}"
            val out = mutableListOf<Event>()
            try {
                c.contentResolver.query(uri, proj, sel, null, "${CalendarContract.Instances.BEGIN} ASC")?.use { cur ->
                    while (cur.moveToNext()) {
                        val e = Event(
                            cur.getLong(0), cur.getString(1).orEmpty(), cur.getLong(2), cur.getLong(3),
                            cur.getInt(4) == 1, cur.getInt(5) or (0xFF shl 24),
                        )
                        val over = if (e.allDay) {
                            !Instant.ofEpochMilli(e.end).atOffset(ZoneOffset.UTC).toLocalDate().isAfter(today)
                        } else e.end <= now
                        if (!over) out += e
                    }
                }
            } catch (_: SecurityException) {
                return emptyList()
            }
            // Ongoing multi-day all-day events count as today; all-day first within a day.
            return out.sortedWith(compareBy<Event>({ maxOf(it.day(zone), today) }, { !it.allDay }, { it.begin }))
        }

        /**
         * Widget content with at most [maxRows] events; [events] null = no calendar permission.
         */
        fun build(c: Context, events: List<Event>?, maxRows: Int): RemoteViews {
            val v = RemoteViews(c.packageName, R.layout.widget_agenda)
            val cfg = WidgetUpdater.firstClockConfig(c)
            val p = cfg.palette(c)
            v.setColorStateList(R.id.widget_root, "setBackgroundTintList", ColorStateList.valueOf(p.card))
            v.setColorStateList(R.id.widget_root, "setForegroundTintList", ColorStateList.valueOf(p.stroke))
            Glass.apply(v, cfg, p)
            v.setTextColor(R.id.ag_day, p.accent)
            v.setTextColor(R.id.ag_date, p.secondary)
            v.setCharSequence(R.id.ag_date, "setFormat12Hour", cfg.datePattern)
            v.setCharSequence(R.id.ag_date, "setFormat24Hour", cfg.datePattern)
            v.setColorStateList(R.id.ag_icon, "setImageTintList", ColorStateList.valueOf(p.accent))
            v.setTextColor(R.id.ag_empty, p.secondary)
            v.setTextColor(R.id.ag_more, p.secondary)
            v.setOnClickPendingIntent(R.id.ag_header, activity(c, REQ_HEADER, calendarApp()))
            ROWS.forEach { v.setViewVisibility(it[0], View.GONE) } // the layout shows 2 sample rows

            if (events == null) {
                v.setViewVisibility(R.id.ag_empty, View.VISIBLE)
                v.setTextViewText(R.id.ag_empty, c.getString(R.string.ag_allow))
                v.setOnClickPendingIntent(R.id.ag_empty, activity(c, REQ_HEADER + 1,
                    Intent(c, MainActivity::class.java).putExtra(MainActivity.EXTRA_ASK_CALENDAR, true)
                        .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TASK))) // fresh start → reads the extra
                return v
            }
            if (events.isEmpty()) {
                v.setViewVisibility(R.id.ag_empty, View.VISIBLE)
                v.setTextViewText(R.id.ag_empty, c.getString(R.string.ag_empty))
                v.setOnClickPendingIntent(R.id.ag_empty, activity(c, REQ_HEADER + 1, calendarApp()))
                return v
            }
            val shown = events.take(maxRows.coerceAtMost(ROWS.size))
            shown.forEachIndexed { i, e ->
                val ids = ROWS[i]
                v.setViewVisibility(ids[0], View.VISIBLE)
                v.setColorStateList(ids[1], "setImageTintList", ColorStateList.valueOf(e.color))
                v.setTextViewText(ids[2], e.title.ifBlank { c.getString(R.string.ag_untitled) })
                v.setTextColor(ids[2], p.primary)
                v.setTextViewText(ids[3], whenText(c, cfg, e))
                v.setTextColor(ids[3], p.secondary)
                v.setOnClickPendingIntent(ids[0], activity(c, REQ_ROW + i, eventIntent(e)))
            }
            val more = events.size - shown.size
            if (more > 0 && maxRows > 1) { // no room for it in the 1-row size
                v.setViewVisibility(R.id.ag_more, View.VISIBLE)
                v.setTextViewText(R.id.ag_more, c.getString(R.string.ag_more, more))
            }
            return v
        }

        /** "09:00 – 10:00", "Now · until 10:00", "Tomorrow · 09:00", "Fri 5 Dec · All day"… */
        fun whenText(c: Context, cfg: WidgetConfig, e: Event, now: Long = System.currentTimeMillis()): String {
            val zone = ZoneId.systemDefault()
            val today = LocalDate.now(zone)
            val day = maxOf(e.day(zone), today)
            val time = DateTimeFormatter.ofPattern(if (cfg.is24h(c)) "HH:mm" else "h:mm a")
            fun t(ms: Long) = Instant.ofEpochMilli(ms).atZone(zone).format(time)
            val hours = when {
                e.allDay -> c.getString(R.string.ag_all_day)
                e.begin <= now -> return c.getString(R.string.ag_now, t(e.end))
                else -> "${t(e.begin)} – ${t(e.end)}"
            }
            return when (day) {
                today -> hours
                today.plusDays(1) -> "${c.getString(R.string.ag_tomorrow)} · $hours"
                else -> "${day.format(DateTimeFormatter.ofPattern("EEE d MMM"))} · $hours"
            }
        }

        private fun calendarApp() = Intent(Intent.ACTION_VIEW, CalendarContract.CONTENT_URI.buildUpon()
            .appendPath("time").appendPath(System.currentTimeMillis().toString()).build())

        private fun eventIntent(e: Event) =
            Intent(Intent.ACTION_VIEW, ContentUris.withAppendedId(CalendarContract.Events.CONTENT_URI, e.id))
                .putExtra(CalendarContract.EXTRA_EVENT_BEGIN_TIME, e.begin)
                .putExtra(CalendarContract.EXTRA_EVENT_END_TIME, e.end)

        private fun activity(c: Context, req: Int, intent: Intent): PendingIntent = PendingIntent.getActivity(
            c, req, intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }
}
