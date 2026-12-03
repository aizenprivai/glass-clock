package com.aizen.glassweather.ui.settings

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings as AndroidSettings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.TimePickerDefaults
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.aizen.glassweather.R
import com.aizen.glassweather.data.Settings
import com.aizen.glassweather.data.SettingsStore
import com.aizen.glassweather.data.UpdateCheck
import com.aizen.glassweather.data.Units
import com.aizen.glassweather.ui.components.glass
import com.aizen.glassweather.ui.rememberLocationToggle
import com.aizen.glassweather.ui.theme.Amber
import com.aizen.glassweather.ui.theme.TextDim
import com.aizen.glassweather.ui.theme.TextFaint
import com.aizen.glassweather.work.Schedules
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.launch

private const val SOURCE = "https://github.com/aizenprivai/glass-clock/tree/glass-weather"
private const val OPEN_METEO = "https://open-meteo.com/"

/** Which notification switch asked for the permission. */
private enum class Notif { RAIN, MORNING }

/**
 * Settings: units, display, location, notifications (with the permission asked when one is
 * turned on), updates and credits. Every change applies at once (all screens observe the store)
 * and the background work is re-synced.
 */
@Composable
fun SettingsScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val settings by SettingsStore.get(context).collectAsStateWithLifecycle()
    val toggleLocation = rememberLocationToggle()
    val snack = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    var notifAllowed by remember { mutableStateOf(Schedules.canNotify(context)) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { notifAllowed = Schedules.canNotify(context) }
    var pending by remember { mutableStateOf<Notif?>(null) }
    var credits by remember { mutableStateOf<String?>(null) }

    fun enable(n: Notif) = SettingsStore.update(context) {
        if (n == Notif.RAIN) it.copy(rainAlert = true) else it.copy(morningSummary = true)
    }
    val askNotif = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        notifAllowed = granted
        if (granted) pending?.let { enable(it) }
        pending = null
    }
    fun toggle(n: Notif, on: Boolean) {
        when {
            !on -> SettingsStore.update(context) { if (n == Notif.RAIN) it.copy(rainAlert = false) else it.copy(morningSummary = false) }
            Schedules.canNotify(context) -> enable(n)
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU -> { pending = n; askNotif.launch(Manifest.permission.POST_NOTIFICATIONS) }
        }
    }
    // Background work follows the switches and the summary time.
    LaunchedEffect(settings.rainAlert, settings.morningSummary, settings.morningHour, settings.morningMinute) { Schedules.sync(context) }

    val info = remember { context.packageManager.getPackageInfo(context.packageName, 0) }
    fun open(intent: Intent) = runCatching { context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
    val texts = Texts(
        latest = stringResource(R.string.update_latest),
        failed = stringResource(R.string.update_failed),
        available = stringResource(R.string.update_available, "%s"),
    )

    SettingsContent(
        s = settings,
        version = info.versionName ?: "",
        notifAllowed = notifAllowed,
        snack = snack,
        onBack = onBack,
        onChange = { f -> SettingsStore.update(context, f) },
        onToggleLocation = toggleLocation,
        onRain = { toggle(Notif.RAIN, it) },
        onMorning = { toggle(Notif.MORNING, it) },
        onNotifSettings = {
            open(Intent(AndroidSettings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(AndroidSettings.EXTRA_APP_PACKAGE, context.packageName))
        },
        onAppInfo = { open(Intent(AndroidSettings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null))) },
        onCheckNow = {
            scope.launch {
                val u = UpdateCheck.check(context, info.longVersionCode, force = true)
                val msg = when {
                    u != null -> texts.available.format(u.version)
                    UpdateCheck.lastFailed(context) -> texts.failed
                    else -> texts.latest
                }
                snack.showSnackbar(msg)
            }
        },
        onLink = { open(Intent(Intent.ACTION_VIEW, Uri.parse(it))) },
        onCredits = { credits = runCatching { context.assets.open("CREDITS.md").bufferedReader().use { it.readText() } }.getOrDefault("") },
    )
    credits?.let { text ->
        AlertDialog(
            onDismissRequest = { credits = null },
            confirmButton = { TextButton(onClick = { credits = null }) { Text(stringResource(R.string.ok)) } },
            title = { Text(stringResource(R.string.set_photos)) },
            text = {
                Text(text.replace(Regex("""[#*`]"""), "").trim(), style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.verticalScroll(rememberScrollState()))
            },
        )
    }
}

private class Texts(val latest: String, val failed: String, val available: String)

/** Stateless body of [SettingsScreen] (also what the render tests draw). */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun SettingsContent(
    s: Settings, version: String, notifAllowed: Boolean, snack: SnackbarHostState,
    onBack: () -> Unit, onChange: ((Settings) -> Settings) -> Unit, onToggleLocation: (Boolean) -> Unit,
    onRain: (Boolean) -> Unit, onMorning: (Boolean) -> Unit, onNotifSettings: () -> Unit, onAppInfo: () -> Unit,
    onCheckNow: () -> Unit, onLink: (String) -> Unit, onCredits: () -> Unit,
) {
    var timeDialog by remember { mutableStateOf(false) }
    val u = s.units
    fun units(f: (Units) -> Units) = onChange { it.copy(units = f(it.units)) }
    val time = LocalTime.of(s.morningHour, s.morningMinute)
    val is24 = u.use24h ?: android.text.format.DateFormat.is24HourFormat(LocalContext.current)

    Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0xFF16202E), Color(0xFF26364C), Color(0xFF1A2433))))) {
        Column(Modifier.fillMaxSize().statusBarsPadding()) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, stringResource(R.string.back), tint = Color.White) }
                Text(stringResource(R.string.settings), style = MaterialTheme.typography.headlineSmall, color = Color.White)
            }
            Column(
                Modifier.fillMaxSize().verticalScroll(rememberScrollState()).navigationBarsPadding()
                    .padding(start = 16.dp, end = 16.dp, bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Section(stringResource(R.string.set_units)) {
                    Choice(stringResource(R.string.set_temp), u.temp, listOf(Units.Temp.C to "°C", Units.Temp.F to "°F")) { v -> units { it.copy(temp = v) } }
                    Line()
                    Choice(stringResource(R.string.set_wind), u.wind,
                        listOf(Units.Wind.KMH to "km/h", Units.Wind.MS to "m/s", Units.Wind.MPH to "mph", Units.Wind.KN to "kn")) { v -> units { it.copy(wind = v) } }
                    Line()
                    Choice(stringResource(R.string.set_precip), u.precip, listOf(Units.Precip.MM to "mm", Units.Precip.IN to "in")) { v -> units { it.copy(precip = v) } }
                    Line()
                    Choice(stringResource(R.string.set_pressure), u.pressure,
                        listOf(Units.Pressure.HPA to "hPa", Units.Pressure.INHG to "inHg", Units.Pressure.MMHG to "mmHg")) { v -> units { it.copy(pressure = v) } }
                    Line()
                    Choice(stringResource(R.string.set_time), u.use24h,
                        listOf(null to stringResource(R.string.set_time_system), true to stringResource(R.string.set_time_24), false to stringResource(R.string.set_time_12))) { v ->
                        units { it.copy(use24h = v) }
                    }
                }
                Section(stringResource(R.string.set_display)) {
                    Toggle(stringResource(R.string.set_animations), stringResource(R.string.set_animations_sub), s.animations) { on -> onChange { it.copy(animations = on) } }
                }
                Section(stringResource(R.string.set_location)) {
                    Toggle(stringResource(R.string.current_location), stringResource(R.string.set_location_sub), s.useLocation, onToggleLocation)
                }
                Section(stringResource(R.string.set_notifications)) {
                    Toggle(stringResource(R.string.set_rain), stringResource(R.string.set_rain_sub), s.rainAlert && notifAllowed, onRain)
                    Line()
                    Toggle(stringResource(R.string.set_morning), stringResource(R.string.set_morning_sub), s.morningSummary && notifAllowed, onMorning)
                    if (s.morningSummary) {
                        Line()
                        Value(stringResource(R.string.set_morning_time),
                            time.format(DateTimeFormatter.ofPattern(if (is24) "HH:mm" else "h:mm a"))) { timeDialog = true }
                    }
                    if (!notifAllowed && (s.rainAlert || s.morningSummary)) {
                        Line()
                        Action(stringResource(R.string.set_notif_denied), stringResource(R.string.set_notif_open), onNotifSettings)
                    }
                    Line()
                    Note(stringResource(R.string.set_notif_place))
                    Action(stringResource(R.string.set_battery), stringResource(R.string.set_battery_open), onAppInfo)
                }
                Section(stringResource(R.string.set_updates)) {
                    Toggle(stringResource(R.string.set_update_auto), stringResource(R.string.set_version, version), s.updateCheck) { on -> onChange { it.copy(updateCheck = on) } }
                    Line()
                    Value(stringResource(R.string.set_update_now), "", onCheckNow)
                }
                Section(stringResource(R.string.set_about)) {
                    Value(stringResource(R.string.set_data), "↗") { onLink(OPEN_METEO) }
                    Line()
                    Value(stringResource(R.string.set_photos), "›", onCredits)
                    Line()
                    Value(stringResource(R.string.set_source), "↗") { onLink(SOURCE) }
                }
            }
        }
        SnackbarHost(snack, Modifier.align(Alignment.BottomCenter).navigationBarsPadding())
    }

    if (timeDialog) {
        val state = rememberTimePickerState(s.morningHour, s.morningMinute, is24)
        AlertDialog(
            onDismissRequest = { timeDialog = false },
            confirmButton = {
                TextButton(onClick = {
                    timeDialog = false
                    onChange { it.copy(morningHour = state.hour, morningMinute = state.minute) }
                }) { Text(stringResource(R.string.ok)) }
            },
            dismissButton = { TextButton(onClick = { timeDialog = false }) { Text(stringResource(R.string.cancel)) } },
            text = { TimePicker(state, colors = TimePickerDefaults.colors(selectorColor = Amber)) },
        )
    }
}

@Composable
private fun Section(title: String, content: @Composable ColumnScope.() -> Unit) {
    Text(title.uppercase(), style = MaterialTheme.typography.labelMedium, color = TextDim,
        modifier = Modifier.padding(start = 6.dp, top = 14.dp, bottom = 2.dp))
    Column(Modifier.fillMaxWidth().glass(), content = content)
}

@Composable
private fun Line() = HorizontalDivider(Modifier.padding(horizontal = 16.dp), color = Color(0x1AFFFFFF))

@Composable
private fun Toggle(title: String, sub: String?, on: Boolean, onToggle: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable { onToggle(!on) }.heightIn(min = 60.dp).padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge, color = Color.White)
            if (sub != null) Text(sub, style = MaterialTheme.typography.bodySmall, color = TextFaint)
        }
        Spacer(Modifier.width(12.dp))
        Switch(on, onToggle, colors = SwitchDefaults.colors(checkedTrackColor = Amber, checkedThumbColor = Color(0xFF1C1E24)))
    }
}

@Composable
private fun Value(title: String, value: String, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).heightIn(min = 56.dp).padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(title, style = MaterialTheme.typography.bodyLarge, color = Color.White, modifier = Modifier.weight(1f))
        Text(value, style = MaterialTheme.typography.bodyLarge, color = Amber)
    }
}

/** A row showing the current choice; tapping it drops the options down under it. */
@Composable
private fun <T> Choice(title: String, value: T, options: List<Pair<T, String>>, onPick: (T) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        Value(title, options.firstOrNull { it.first == value }?.second ?: "") { open = true }
        DropdownMenu(open, onDismissRequest = { open = false }, modifier = Modifier.align(Alignment.TopEnd)) {
            options.forEach { (v, label) ->
                DropdownMenuItem(
                    text = { Text(label, color = if (v == value) Amber else Color.Unspecified) },
                    onClick = { open = false; onPick(v) },
                )
            }
        }
    }
}

@Composable
private fun Note(text: String) =
    Text(text, style = MaterialTheme.typography.bodySmall, color = TextDim, modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 12.dp))

@Composable
private fun Action(text: String, action: String, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 8.dp, top = 4.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(text, style = MaterialTheme.typography.bodySmall, color = TextDim, modifier = Modifier.weight(1f))
        TextButton(onClick = onClick) { Text(action, color = Amber) }
    }
}
