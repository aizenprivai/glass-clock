package com.aizen.glassclock.clock.data

import android.icu.text.TimeZoneNames
import java.util.Locale

/** A place for the world clocks: an IANA time zone and its city name in the user's language. */
data class City(val zone: String, val name: String)

/**
 * Cities come from the time-zone database itself (one per zone, e.g. Europe/Paris → "Paris"), with
 * names translated by ICU, so the list works offline in every language without a bundled file.
 */
object Cities {
    private val regions = listOf("Africa/", "America/", "Antarctica/", "Asia/", "Atlantic/", "Australia/", "Europe/", "Indian/", "Pacific/")

    /** Display name of [zone] ("America/New_York" → "New York" / "New York"). */
    fun name(zone: String, locale: Locale = Locale.getDefault()): String =
        TimeZoneNames.getInstance(locale).getExemplarLocationName(zone)
            ?: zone.substringAfterLast('/').replace('_', ' ')

    /** All selectable cities, sorted by name. */
    fun all(locale: Locale = Locale.getDefault()): List<City> = java.util.TimeZone.getAvailableIDs()
        .filter { id -> regions.any { id.startsWith(it) } && id.count { it == '/' } >= 1 }
        .map { City(it, name(it, locale)) }
        .distinctBy { it.name }
        .sortedBy { it.name }

    /** Cities whose name or zone id contains [query] (accents and case ignored). */
    fun search(query: String, all: List<City>): List<City> {
        val q = fold(query.trim())
        if (q.isEmpty()) return all
        return all.filter { fold(it.name).contains(q) || fold(it.zone).contains(q) }
    }

    private fun fold(s: String): String =
        java.text.Normalizer.normalize(s, java.text.Normalizer.Form.NFD).replace(Regex("\\p{M}+"), "").lowercase()
}
