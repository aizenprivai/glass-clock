package com.aizen.glassweather.data

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** User settings, persisted in SharedPreferences and observable from the UI. */
data class Settings(
    val units: Units = Units(),
    /** Show the device's position as the first page. */
    val useLocation: Boolean = true,
    val rainAlert: Boolean = false,
    val morningSummary: Boolean = false,
    /** Ambient sky animations (can be turned off; also off when the system removes animations). */
    val animations: Boolean = true,
)

object SettingsStore {
    private const val FILE = "settings"
    private var flow: MutableStateFlow<Settings>? = null

    fun get(c: Context): StateFlow<Settings> = flow ?: MutableStateFlow(load(c)).also { flow = it }

    fun current(c: Context): Settings = get(c).value

    fun update(c: Context, f: (Settings) -> Settings) {
        val s = f(current(c))
        (get(c) as MutableStateFlow).value = s
        save(c, s)
    }

    private fun sp(c: Context) = c.applicationContext.getSharedPreferences(FILE, Context.MODE_PRIVATE)

    private fun load(c: Context): Settings {
        val p = sp(c)
        fun <E : Enum<E>> e(values: Array<E>, key: String, def: E) =
            values.firstOrNull { it.name == p.getString(key, null) } ?: def
        return Settings(
            units = Units(
                temp = e(Units.Temp.entries.toTypedArray(), "temp", Units.Temp.C),
                wind = e(Units.Wind.entries.toTypedArray(), "wind", Units.Wind.KMH),
                precip = e(Units.Precip.entries.toTypedArray(), "precip", Units.Precip.MM),
                pressure = e(Units.Pressure.entries.toTypedArray(), "pressure", Units.Pressure.HPA),
                use24h = if (p.contains("h24")) p.getBoolean("h24", true) else null,
            ),
            useLocation = p.getBoolean("location", true),
            rainAlert = p.getBoolean("rain_alert", false),
            morningSummary = p.getBoolean("morning", false),
            animations = p.getBoolean("animations", true),
        )
    }

    private fun save(c: Context, s: Settings) {
        sp(c).edit().apply {
            putString("temp", s.units.temp.name)
            putString("wind", s.units.wind.name)
            putString("precip", s.units.precip.name)
            putString("pressure", s.units.pressure.name)
            if (s.units.use24h == null) remove("h24") else putBoolean("h24", s.units.use24h)
            putBoolean("location", s.useLocation)
            putBoolean("rain_alert", s.rainAlert)
            putBoolean("morning", s.morningSummary)
            putBoolean("animations", s.animations)
        }.apply()
    }
}
