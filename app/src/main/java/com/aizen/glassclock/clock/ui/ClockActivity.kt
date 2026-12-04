package com.aizen.glassclock.clock.ui

import androidx.core.content.edit
import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.provider.AlarmClock
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.aizen.glassclock.MainActivity
import com.aizen.glassclock.R
import com.aizen.glassclock.clock.alarm.AlarmScheduler
import com.aizen.glassclock.clock.data.ClockStore
import com.aizen.glassclock.clock.domain.Alarm
import com.aizen.glassclock.clock.domain.AlarmSchedule
import com.aizen.glassclock.clock.live.ClockActionReceiver
import com.aizen.glassclock.clock.live.LiveNotifications
import com.aizen.glassclock.clock.live.Stopwatches
import com.aizen.glassclock.clock.live.Timers
import com.aizen.glassclock.island.IslandProbeActivity
import com.aizen.glassclock.ui.components.LocalRain
import com.aizen.glassclock.ui.components.glass
import com.aizen.glassclock.ui.sky.Backdrop
import com.aizen.glassclock.ui.sky.SkyBackground
import com.aizen.glassclock.ui.theme.Amber
import com.aizen.glassclock.ui.theme.GlassClockTheme
import com.aizen.glassclock.ui.theme.LocalReduceMotion
import com.aizen.glassclock.ui.theme.TextDim
import java.time.ZonedDateTime
import java.util.Calendar

/**
 * The clock app: Alarms, Timers, Stopwatch and World tabs on the chosen sky, with Settings, the
 * alarm editor and the city search as full screens over it. Also answers the system's clock
 * intents (set an alarm or a timer, show alarms/timers) so other apps and assistants can use it.
 */
class ClockActivity : ComponentActivity() {

    private sealed interface Overlay {
        data object None : Overlay
        data class EditAlarm(val alarm: Alarm?) : Overlay
        data object Settings : Overlay
        data object AddCity : Overlay
    }

    private var tab by mutableIntStateOf(TAB_ALARMS)
    private var overlay by mutableStateOf<Overlay>(Overlay.None)
    private var backdrop by mutableStateOf(Backdrop.AUTO)
    private var resumed by mutableIntStateOf(0)
    private var credits by mutableStateOf<String?>(null)

    private val askNotifications = registerForActivityResult(ActivityResultContracts.RequestPermission()) { resumed++ }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        backdrop = Backdrop.load(this)
        LiveNotifications.ensureChannels(this)
        // Cheap and idempotent: makes sure everything is armed (first launch, after an update...).
        AlarmScheduler.rescheduleAll(this)
        if (savedInstanceState == null) handle(intent)
        maybeAskNotifications()
        val still = android.provider.Settings.Global.getFloat(
            contentResolver, android.provider.Settings.Global.ANIMATOR_DURATION_SCALE, 1f,
        ) == 0f
        setContent {
            GlassClockTheme {
                CompositionLocalProvider(LocalReduceMotion provides still) { App() }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handle(intent)
    }

    override fun onResume() {
        super.onResume()
        resumed++
    }

    private fun maybeAskNotifications() {
        if (Build.VERSION.SDK_INT < 33) return
        if (checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED) return
        val prefs = getSharedPreferences("glass_ui", MODE_PRIVATE)
        if (prefs.getBoolean("asked_notif", false)) return
        prefs.edit { putBoolean("asked_notif", true) }
        askNotifications.launch(Manifest.permission.POST_NOTIFICATIONS)
    }

    /** Clock intents from other apps, the widgets and our notifications. */
    private fun handle(intent: Intent?) {
        intent ?: return
        when (intent.action) {
            AlarmClock.ACTION_SET_ALARM -> {
                tab = TAB_ALARMS
                if (intent.hasExtra(AlarmClock.EXTRA_HOUR)) {
                    val store = ClockStore.get(this)
                    val s = store.settings.value
                    val days = intent.getIntegerArrayListExtra(AlarmClock.EXTRA_DAYS).orEmpty()
                        .fold(0) { acc, d -> acc or (1 shl ((if (d == Calendar.SUNDAY) 7 else d - 1) - 1)) }
                    val a = Alarm(
                        id = store.newId(),
                        hour = intent.getIntExtra(AlarmClock.EXTRA_HOUR, 7).coerceIn(0, 23),
                        minute = intent.getIntExtra(AlarmClock.EXTRA_MINUTES, 0).coerceIn(0, 59),
                        days = days, label = intent.getStringExtra(AlarmClock.EXTRA_MESSAGE).orEmpty(),
                        vibrate = intent.getBooleanExtra(AlarmClock.EXTRA_VIBRATE, s.vibrate),
                        sound = s.sound, gradualSeconds = s.gradualSeconds, snoozeMinutes = s.snoozeMinutes,
                    )
                    saveAlarm(a)
                    if (intent.getBooleanExtra(AlarmClock.EXTRA_SKIP_UI, false)) finish()
                } else {
                    overlay = Overlay.EditAlarm(null)
                }
            }
            AlarmClock.ACTION_SET_TIMER -> {
                tab = TAB_TIMERS
                val seconds = intent.getIntExtra(AlarmClock.EXTRA_LENGTH, 0)
                if (seconds > 0) {
                    Timers.add(this, intent.getStringExtra(AlarmClock.EXTRA_MESSAGE).orEmpty(), seconds * 1000L)
                    if (intent.getBooleanExtra(AlarmClock.EXTRA_SKIP_UI, false)) finish()
                }
            }
            AlarmClock.ACTION_SHOW_ALARMS -> tab = TAB_ALARMS
            AlarmClock.ACTION_SHOW_TIMERS -> tab = TAB_TIMERS
        }
        if (intent.hasExtra(EXTRA_TAB)) {
            tab = intent.getIntExtra(EXTRA_TAB, TAB_ALARMS)
            overlay = Overlay.None
        }
    }

    /** Stores and arms [a], then says when it rings ("Alarm set for 7 h 12 min from now"). */
    private fun saveAlarm(a: Alarm) {
        ClockStore.get(this).putAlarm(a)
        LiveNotifications.cancelSnooze(this, a.id)
        AlarmScheduler.schedule(this, a)
        val now = ZonedDateTime.now()
        AlarmSchedule.next(a, now)?.let { ring ->
            Toast.makeText(this, getString(R.string.clk_set_for, untilText(this, now, ring)), Toast.LENGTH_SHORT).show()
        }
    }

    @Composable
    private fun App() {
        val store = ClockStore.get(this)
        val alarms by store.alarms.collectAsState()
        val timers by store.timers.collectAsState()
        val stopwatch by store.stopwatch.collectAsState()
        val cities by store.cities.collectAsState()
        val settings by store.settings.collectAsState()
        val scene = backdrop.scene()
        val ov = overlay

        BackHandler(enabled = ov != Overlay.None) { overlay = Overlay.None }

        Box(Modifier.fillMaxSize()) {
            SkyBackground(scene.sky, scene.time, Modifier.fillMaxSize(), intensity = scene.intensity)
            CompositionLocalProvider(LocalRain provides scene.rain) {
                Column(Modifier.fillMaxSize().statusBarsPadding().imePadding()) {
                    TopBar(ov)
                    val body = Modifier.weight(1f).fillMaxWidth().padding(horizontal = 16.dp)
                    when (ov) {
                        Overlay.AddCity -> Box(body.padding(bottom = 16.dp).navigationBarsPadding()) {
                            CityPicker(cities) { c ->
                                store.putCities(cities + c.zone)
                                overlay = Overlay.None
                            }
                        }
                        else -> Column(body.verticalScroll(rememberScrollState())) {
                            when (ov) {
                                is Overlay.EditAlarm -> AlarmEditor(
                                    ov.alarm, settings,
                                    onSave = {
                                        saveAlarm(it)
                                        overlay = Overlay.None
                                    },
                                    onDelete = {
                                        AlarmScheduler.cancel(this@ClockActivity, it.id)
                                        LiveNotifications.cancelSnooze(this@ClockActivity, it.id)
                                        store.removeAlarm(it.id)
                                        overlay = Overlay.None
                                    },
                                    onCancel = { overlay = Overlay.None },
                                    newId = { store.newId() },
                                )
                                Overlay.Settings -> SettingsScreen(
                                    backdrop, settings,
                                    version = packageManager.getPackageInfo(packageName, 0).versionName ?: "",
                                    refreshKey = resumed,
                                    a = settingsActions(),
                                )
                                else -> Tabs(alarms, timers, stopwatch, cities)
                            }
                            Spacer(Modifier.height(24.dp))
                        }
                    }
                    if (ov == Overlay.None) {
                        GlassNavBar(
                            listOf(
                                R.drawable.ic_tab_alarm to stringResource(R.string.clk_tab_alarms),
                                R.drawable.ic_tab_timer to stringResource(R.string.clk_tab_timers),
                                R.drawable.ic_tab_stopwatch to stringResource(R.string.clk_tab_stopwatch),
                                R.drawable.ic_tab_world to stringResource(R.string.clk_tab_world),
                            ),
                            selected = tab, onSelect = { tab = it },
                            modifier = Modifier.navigationBarsPadding().padding(horizontal = 16.dp, vertical = 10.dp),
                        )
                    }
                }
            }
        }
        credits?.let { text ->
            AlertDialog(
                onDismissRequest = { credits = null },
                confirmButton = { TextButton(onClick = { credits = null }) { Text(stringResource(R.string.clk_ok), color = Amber) } },
                title = { Text(stringResource(R.string.set_photos)) },
                text = {
                    Text(text.replace(Regex("""[#*`]"""), "").trim(), style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.verticalScroll(rememberScrollState()))
                },
            )
        }
    }

    @Composable
    private fun TopBar(ov: Overlay) {
        Row(Modifier.fillMaxWidth().padding(start = 8.dp, end = 4.dp, top = 4.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            if (ov != Overlay.None) {
                IconButton(onClick = { overlay = Overlay.None }) {
                    Icon(painterResource(R.drawable.ic_back), stringResource(R.string.island_back), tint = Color.White)
                }
            }
            val title = when (ov) {
                is Overlay.EditAlarm -> stringResource(if (ov.alarm == null) R.string.clk_new_alarm else R.string.clk_edit_alarm)
                Overlay.Settings -> stringResource(R.string.set_title)
                Overlay.AddCity -> stringResource(R.string.clk_add_city)
                Overlay.None -> stringResource(
                    when (tab) {
                        TAB_TIMERS -> R.string.clk_tab_timers
                        TAB_STOPWATCH -> R.string.clk_tab_stopwatch
                        TAB_WORLD -> R.string.clk_tab_world
                        else -> R.string.clk_tab_alarms
                    },
                )
            }
            Text(title, style = MaterialTheme.typography.headlineSmall, color = Color.White,
                modifier = Modifier.weight(1f).padding(start = if (ov == Overlay.None) 12.dp else 0.dp))
            if (ov == Overlay.None) {
                IconButton(onClick = { overlay = Overlay.Settings }) {
                    Icon(painterResource(R.drawable.ic_gear), stringResource(R.string.set_title), tint = Color.White)
                }
            }
        }
    }

    @Composable
    private fun Tabs(
        alarms: List<Alarm>,
        timers: List<com.aizen.glassclock.clock.domain.ClockTimer>,
        stopwatch: com.aizen.glassclock.clock.domain.Stopwatch,
        cities: List<String>,
    ) {
        val c = this
        when (tab) {
            TAB_TIMERS -> TimersScreen(timers, TimerActions(
                add = { label, ms -> Timers.add(c, label, ms) },
                start = { Timers.start(c, it) }, pause = { Timers.pause(c, it) }, reset = { Timers.reset(c, it) },
                plusMinute = { Timers.plusMinute(c, it) }, delete = { Timers.delete(c, it) },
            ))
            TAB_STOPWATCH -> StopwatchScreen(
                stopwatch, onStart = { Stopwatches.start(c) }, onPause = { Stopwatches.pause(c) },
                onLap = { Stopwatches.lap(c) }, onReset = { Stopwatches.reset(c) },
            )
            TAB_WORLD -> WorldScreen(cities, onAdd = { overlay = Overlay.AddCity },
                onRemove = { z -> ClockStore.get(c).putCities(cities - z) })
            else -> Column {
                @Suppress("UNUSED_VARIABLE") val r = resumed // re-check after visiting the settings
                if (Reliability.problems(c).isNotEmpty()) ReliabilityBanner { overlay = Overlay.Settings }
                AlarmsScreen(
                    alarms,
                    onToggle = { a, on ->
                        val changed = a.copy(enabled = on, snoozeUntil = 0, skipDate = if (on) a.skipDate else null)
                        if (on) saveAlarm(changed) else {
                            ClockStore.get(c).putAlarm(changed)
                            AlarmScheduler.schedule(c, changed)
                            ClockActionReceiver.cancelSnooze(c, a.id)
                        }
                    },
                    onOpen = { overlay = Overlay.EditAlarm(it) },
                )
            }
        }
    }

    @Composable
    private fun ReliabilityBanner(onClick: () -> Unit) {
        Column(Modifier.fillMaxWidth().padding(bottom = 12.dp).glass().clickable(onClick = onClick).padding(16.dp)) {
            Text(stringResource(R.string.rel_banner), style = MaterialTheme.typography.titleSmall, color = Amber)
            Text(stringResource(R.string.rel_banner_sub), style = MaterialTheme.typography.bodySmall, color = TextDim)
        }
    }

    private fun settingsActions() = SettingsActions(
        setBackdrop = {
            backdrop = it
            Backdrop.save(this, it)
        },
        setSettings = { ClockStore.get(this).putSettings(it) },
        testAlarm = {
            // A one-time alarm two minutes from now (alarms have minute precision: 1–2 min).
            val t = ZonedDateTime.now().plusMinutes(2)
            val store = ClockStore.get(this)
            val s = store.settings.value
            saveAlarm(Alarm(store.newId(), t.hour, t.minute, label = getString(R.string.set_test_label),
                sound = s.sound, gradualSeconds = 0, snoozeMinutes = s.snoozeMinutes, vibrate = s.vibrate))
            Toast.makeText(this, R.string.set_test_hint, Toast.LENGTH_LONG).show()
        },
        openWidgets = { startActivity(Intent(this, MainActivity::class.java)) },
        openIslandTest = { startActivity(Intent(this, IslandProbeActivity::class.java)) },
        showCredits = {
            credits = runCatching { assets.open("CREDITS.md").bufferedReader().use { it.readText() } }.getOrDefault("")
        },
    )

    companion object {
        const val EXTRA_TAB = "tab"
        const val TAB_ALARMS = 0
        const val TAB_TIMERS = 1
        const val TAB_STOPWATCH = 2
        const val TAB_WORLD = 3
    }
}
