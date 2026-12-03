package com.aizen.glassweather.data

/**
 * Rain over the next ~3 hours from Open-Meteo's 15-min data. Each value is the precipitation of
 * the PRECEDING 15 minutes, so a slot stamped t covers t − 15 min … t. Native 15-min models cover
 * Central Europe (incl. France: AROME) and North America; elsewhere the values are interpolated.
 */
object Nowcast {
    /** mm per 15 min below which a slot counts as dry. */
    const val WET = 0.1
    private const val SLOT = 15 * 60_000L

    /** What to say about the coming rain. */
    sealed interface State {
        data object Dry : State
        /** Raining through the whole window. */
        data object AllWindow : State
        data class StartsIn(val minutes: Int) : State
        data class StopsIn(val minutes: Int) : State
    }

    /** One 15-min slot still ahead: start time and mm. */
    data class Slot(val start: Long, val mm: Double)

    fun slots(f: Forecast, now: Long = System.currentTimeMillis()): List<Slot> =
        f.rain15.filter { it.first > now }.map { (t, mm) -> Slot(t - SLOT, mm) }

    fun state(slots: List<Slot>, now: Long = System.currentTimeMillis()): State {
        if (slots.isEmpty()) return State.Dry
        val wetNow = slots.first().mm >= WET
        return if (wetNow) {
            val end = slots.firstOrNull { it.mm < WET } ?: return State.AllWindow
            State.StopsIn(minutes(end.start - now))
        } else {
            val start = slots.firstOrNull { it.mm >= WET } ?: return State.Dry
            State.StartsIn(minutes(start.start - now))
        }
    }

    /** Rounded to 5 minutes, never less than 0. */
    fun minutes(ms: Long): Int = maxOf(0, ((ms + 150_000L) / 300_000L * 5).toInt())
}
