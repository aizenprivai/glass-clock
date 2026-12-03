package com.aizen.glassweather.data

import java.time.Instant
import kotlin.math.cos
import kotlin.math.PI

/** Moon phase computed locally from the synodic month (accurate to a few hours). */
object Moon {
    private const val SYNODIC_DAYS = 29.530588853
    /** A known new moon: 2000-01-06 18:14 UTC. */
    private const val EPOCH_MS = 947_182_440_000L

    /** Age in [0, 1): 0 new, 0.25 first quarter, 0.5 full, 0.75 last quarter. */
    fun phase(at: Instant = Instant.now()): Double {
        val days = (at.toEpochMilli() - EPOCH_MS) / 86_400_000.0
        val p = (days / SYNODIC_DAYS) % 1.0
        return if (p < 0) p + 1 else p
    }

    /** Lit fraction of the disc, 0..1. */
    fun illumination(phase: Double) = (1 - cos(2 * PI * phase)) / 2

    /** 0 new, 1 waxing crescent, 2 first quarter, 3 waxing gibbous, 4 full, 5 waning gibbous, 6 last quarter, 7 waning crescent. */
    fun phaseIndex(phase: Double): Int = ((phase * 8 + 0.5).toInt()) % 8

    /** Days until the next full moon. */
    fun daysToFull(phase: Double): Double = ((0.5 - phase + 1) % 1.0) * SYNODIC_DAYS
}
