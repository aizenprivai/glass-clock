package com.aizen.glassclock.clock.domain

/**
 * A countdown timer. While running it only stores when it ends ([endAt], epoch ms), so it keeps
 * counting while the app is closed; paused or idle it stores what is left ([remainingMs]).
 */
data class ClockTimer(
    val id: Int,
    val label: String,
    val durationMs: Long,
    val state: State = State.IDLE,
    val endAt: Long = 0,
    val remainingMs: Long = durationMs,
) {
    enum class State { IDLE, RUNNING, PAUSED, DONE }

    /** Time left at [now] (never negative). */
    fun remaining(now: Long): Long = when (state) {
        State.RUNNING -> (endAt - now).coerceAtLeast(0)
        State.DONE -> 0
        else -> remainingMs
    }

    /** Fraction elapsed 0..1, for the progress ring. */
    fun progress(now: Long): Float =
        if (durationMs <= 0) 1f else (1f - remaining(now).toFloat() / durationMs).coerceIn(0f, 1f)

    fun start(now: Long): ClockTimer = when (state) {
        State.RUNNING -> this
        State.DONE -> copy(state = State.RUNNING, endAt = now + durationMs, remainingMs = durationMs)
        else -> copy(state = State.RUNNING, endAt = now + remainingMs)
    }

    fun pause(now: Long): ClockTimer =
        if (state == State.RUNNING) copy(state = State.PAUSED, remainingMs = remaining(now), endAt = 0) else this

    fun reset(): ClockTimer = copy(state = State.IDLE, endAt = 0, remainingMs = durationMs)

    /** Adds a minute; a finished timer starts again for one minute. */
    fun plusMinute(now: Long): ClockTimer = when (state) {
        State.RUNNING -> copy(endAt = endAt + 60_000)
        State.DONE -> copy(state = State.RUNNING, endAt = now + 60_000, remainingMs = 60_000)
        else -> copy(remainingMs = remainingMs + 60_000)
    }

    fun finished(): ClockTimer = copy(state = State.DONE, endAt = 0, remainingMs = 0)
}

/** Stopwatch: running time is [accumulatedMs] plus the time since [startedAt] (epoch ms) when running. */
data class Stopwatch(
    val running: Boolean = false,
    val startedAt: Long = 0,
    val accumulatedMs: Long = 0,
    /** Total time at each lap, oldest first. */
    val laps: List<Long> = emptyList(),
) {
    fun elapsed(now: Long): Long = accumulatedMs + if (running) (now - startedAt).coerceAtLeast(0) else 0

    fun start(now: Long) = if (running) this else copy(running = true, startedAt = now)
    fun pause(now: Long) = if (!running) this else copy(running = false, accumulatedMs = elapsed(now), startedAt = 0)
    fun lap(now: Long) = if (!running) this else copy(laps = laps + elapsed(now))
    fun reset() = Stopwatch()

    /** Duration of each lap (difference between consecutive totals), oldest first. */
    fun lapDurations(): List<Long> = laps.mapIndexed { i, t -> t - (if (i == 0) 0 else laps[i - 1]) }

    val isIdle: Boolean get() = !running && accumulatedMs == 0L
}

/** "h:mm:ss" / "m:ss" for timers, with tenths ("m:ss.d") for the stopwatch. */
object Durations {
    fun clock(ms: Long, roundUp: Boolean = true): String {
        val total = if (roundUp) (ms + 999) / 1000 else ms / 1000
        val h = total / 3600
        val m = (total % 3600) / 60
        val s = total % 60
        return if (h > 0) "%d:%02d:%02d".format(h, m, s) else "%d:%02d".format(m, s)
    }

    fun stopwatch(ms: Long): String {
        val tenths = (ms / 100) % 10
        return clock(ms, roundUp = false) + "." + tenths
    }
}
