package com.aizen.glassclock.clock.data

import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit
import com.aizen.glassclock.clock.domain.Alarm
import com.aizen.glassclock.clock.domain.ClockTimer
import com.aizen.glassclock.clock.domain.Stopwatch
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate

/** Defaults the user can change in Settings; new alarms start from them. */
data class ClockSettings(
    val snoozeMinutes: Int = 10,
    val gradualSeconds: Int = 30,
    val sound: String = "",
    val vibrate: Boolean = true,
    /** Minutes an unanswered alarm rings before it stops (then a backup ring follows). */
    val ringMinutes: Int = 10,
)

/**
 * Everything the clock app keeps: alarms, timers, stopwatch, world cities and settings, as JSON in
 * SharedPreferences. It lives in **device-protected storage** so the boot receiver can re-arm
 * alarms before the phone is first unlocked (direct boot). Screens observe the [StateFlow]s; every
 * write updates them and the file together.
 *
 * Small data (a few dozen items), so JSON is plenty; no database.
 */
class ClockStore private constructor(context: Context) {

    private val prefs: SharedPreferences = context.createDeviceProtectedStorageContext()
        .getSharedPreferences(FILE, Context.MODE_PRIVATE)

    private val _alarms = MutableStateFlow(readAlarms())
    private val _timers = MutableStateFlow(readTimers())
    private val _stopwatch = MutableStateFlow(readStopwatch())
    private val _cities = MutableStateFlow(readCities())
    private val _settings = MutableStateFlow(readSettings())

    val alarms: StateFlow<List<Alarm>> = _alarms.asStateFlow()
    val timers: StateFlow<List<ClockTimer>> = _timers.asStateFlow()
    val stopwatch: StateFlow<Stopwatch> = _stopwatch.asStateFlow()
    /** Time-zone ids of the world clocks, in the user's order. */
    val cities: StateFlow<List<String>> = _cities.asStateFlow()
    val settings: StateFlow<ClockSettings> = _settings.asStateFlow()

    fun alarm(id: Int): Alarm? = _alarms.value.firstOrNull { it.id == id }
    fun timer(id: Int): ClockTimer? = _timers.value.firstOrNull { it.id == id }

    /** Next free id for a new alarm or timer. */
    @Synchronized
    fun newId(): Int {
        val id = prefs.getInt(K_NEXT_ID, 1)
        prefs.edit(commit = true) { putInt(K_NEXT_ID, id + 1) }
        return id
    }

    @Synchronized
    fun putAlarm(a: Alarm) = writeAlarms(_alarms.value.filter { it.id != a.id } + a)

    @Synchronized
    fun removeAlarm(id: Int) = writeAlarms(_alarms.value.filter { it.id != id })

    @Synchronized
    fun putTimer(t: ClockTimer) {
        val list = _timers.value
        val i = list.indexOfFirst { it.id == t.id }
        writeTimers(if (i < 0) list + t else list.toMutableList().also { it[i] = t })
    }

    @Synchronized
    fun removeTimer(id: Int) = writeTimers(_timers.value.filter { it.id != id })

    @Synchronized
    fun putStopwatch(s: Stopwatch) {
        _stopwatch.value = s
        prefs.edit(commit = true) {
            putString(K_STOPWATCH, JSONObject()
                .put("running", s.running).put("startedAt", s.startedAt).put("acc", s.accumulatedMs)
                .put("laps", JSONArray(s.laps)).toString())
        }
    }

    @Synchronized
    fun putCities(zones: List<String>) {
        _cities.value = zones
        prefs.edit(commit = true) { putString(K_CITIES, JSONArray(zones).toString()) }
    }

    @Synchronized
    fun putSettings(s: ClockSettings) {
        _settings.value = s
        prefs.edit(commit = true) {
            putString(K_SETTINGS, JSONObject()
                .put("snooze", s.snoozeMinutes).put("gradual", s.gradualSeconds).put("sound", s.sound)
                .put("vibrate", s.vibrate).put("ring", s.ringMinutes).toString())
        }
    }

    // --- JSON ---------------------------------------------------------------------------------

    private fun writeAlarms(list: List<Alarm>) {
        val sorted = list.sortedWith(compareBy({ it.hour }, { it.minute }, { it.id }))
        _alarms.value = sorted
        val arr = JSONArray()
        sorted.forEach { a ->
            arr.put(JSONObject()
                .put("id", a.id).put("h", a.hour).put("m", a.minute).put("days", a.days).put("label", a.label)
                .put("on", a.enabled).put("vib", a.vibrate).put("sound", a.sound).put("gradual", a.gradualSeconds)
                .put("snooze", a.snoozeMinutes).put("skip", a.skipDate?.toString() ?: "")
                .put("snoozeUntil", a.snoozeUntil))
        }
        prefs.edit(commit = true) { putString(K_ALARMS, arr.toString()) }
    }

    private fun readAlarms(): List<Alarm> = array(K_ALARMS).map { o ->
        Alarm(
            id = o.getInt("id"), hour = o.getInt("h"), minute = o.getInt("m"), days = o.optInt("days"),
            label = o.optString("label"), enabled = o.optBoolean("on", true), vibrate = o.optBoolean("vib", true),
            sound = o.optString("sound"), gradualSeconds = o.optInt("gradual", 30), snoozeMinutes = o.optInt("snooze", 10),
            skipDate = o.optString("skip").takeIf { it.isNotEmpty() }?.let { runCatching { LocalDate.parse(it) }.getOrNull() },
            snoozeUntil = o.optLong("snoozeUntil"),
        )
    }

    private fun writeTimers(list: List<ClockTimer>) {
        _timers.value = list
        val arr = JSONArray()
        list.forEach { t ->
            arr.put(JSONObject()
                .put("id", t.id).put("label", t.label).put("dur", t.durationMs).put("state", t.state.name)
                .put("end", t.endAt).put("left", t.remainingMs))
        }
        prefs.edit(commit = true) { putString(K_TIMERS, arr.toString()) }
    }

    private fun readTimers(): List<ClockTimer> = array(K_TIMERS).map { o ->
        ClockTimer(
            id = o.getInt("id"), label = o.optString("label"), durationMs = o.getLong("dur"),
            state = runCatching { ClockTimer.State.valueOf(o.getString("state")) }.getOrDefault(ClockTimer.State.IDLE),
            endAt = o.optLong("end"), remainingMs = o.optLong("left", o.getLong("dur")),
        )
    }

    private fun readStopwatch(): Stopwatch {
        val o = prefs.getString(K_STOPWATCH, null)?.let { runCatching { JSONObject(it) }.getOrNull() } ?: return Stopwatch()
        val laps = o.optJSONArray("laps")?.let { a -> List(a.length()) { a.getLong(it) } } ?: emptyList()
        return Stopwatch(o.optBoolean("running"), o.optLong("startedAt"), o.optLong("acc"), laps)
    }

    private fun readCities(): List<String> {
        val a = prefs.getString(K_CITIES, null)?.let { runCatching { JSONArray(it) }.getOrNull() } ?: return emptyList()
        return List(a.length()) { a.getString(it) }
    }

    private fun readSettings(): ClockSettings {
        val o = prefs.getString(K_SETTINGS, null)?.let { runCatching { JSONObject(it) }.getOrNull() } ?: return ClockSettings()
        return ClockSettings(
            o.optInt("snooze", 10), o.optInt("gradual", 30), o.optString("sound"), o.optBoolean("vibrate", true),
            o.optInt("ring", 10),
        )
    }

    private fun array(key: String): List<JSONObject> {
        val a = prefs.getString(key, null)?.let { runCatching { JSONArray(it) }.getOrNull() } ?: return emptyList()
        return List(a.length()) { a.getJSONObject(it) }
    }

    companion object {
        private const val FILE = "clock"
        private const val K_ALARMS = "alarms"
        private const val K_TIMERS = "timers"
        private const val K_STOPWATCH = "stopwatch"
        private const val K_CITIES = "cities"
        private const val K_SETTINGS = "settings"
        private const val K_NEXT_ID = "next_id"

        @Volatile private var instance: ClockStore? = null

        fun get(context: Context): ClockStore =
            instance ?: synchronized(this) { instance ?: ClockStore(context.applicationContext).also { instance = it } }

        /** Tests only: forget the singleton so a fresh store reads from disk. */
        internal fun resetForTests() {
            instance = null
        }
    }
}
