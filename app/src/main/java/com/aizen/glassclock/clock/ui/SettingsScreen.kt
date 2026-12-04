package com.aizen.glassclock.clock.ui

import android.app.Activity
import android.content.Intent
import android.media.RingtoneManager
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.aizen.glassclock.R
import com.aizen.glassclock.clock.data.ClockSettings
import com.aizen.glassclock.ui.sky.Backdrop
import com.aizen.glassclock.ui.theme.Amber
import com.aizen.glassclock.ui.theme.TextDim

/** What the settings screen can ask for. */
class SettingsActions(
    val setBackdrop: (Backdrop) -> Unit,
    val setSettings: (ClockSettings) -> Unit,
    val testAlarm: () -> Unit,
    val openWidgets: () -> Unit,
    val openIslandTest: () -> Unit,
    val showCredits: () -> Unit,
)

/**
 * Settings: look, alarm defaults, HyperOS reliability checklist, widgets, developer tools, about.
 * [refreshKey] changes when the screen comes back from a settings page, so the checks re-run.
 */
@Composable
fun SettingsScreen(
    backdrop: Backdrop,
    settings: ClockSettings,
    version: String,
    @Suppress("UNUSED_PARAMETER") refreshKey: Int,
    a: SettingsActions,
) {
    val ctx = LocalContext.current
    val pickSound = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { r ->
        if (r.resultCode == Activity.RESULT_OK) {
            val uri: Uri? = r.data?.let { androidx.core.content.IntentCompat.getParcelableExtra(it, RingtoneManager.EXTRA_RINGTONE_PICKED_URI, Uri::class.java) }
            a.setSettings(settings.copy(sound = uri?.toString() ?: ""))
        }
    }
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Section(stringResource(R.string.bg_section)) {
            Choice(stringResource(R.string.bg_title), backdrop, Backdrop.entries.map { it to stringResource(it.label) }) { a.setBackdrop(it) }
        }

        Section(stringResource(R.string.set_alarm_defaults)) {
            Choice(stringResource(R.string.clk_snooze_length), settings.snoozeMinutes,
                listOf(5, 10, 15, 20, 30).map { it to stringResource(R.string.clk_n_min, it) }) { a.setSettings(settings.copy(snoozeMinutes = it)) }
            Divider()
            Choice(stringResource(R.string.clk_gradual), settings.gradualSeconds, gradualOptions()) { a.setSettings(settings.copy(gradualSeconds = it)) }
            Divider()
            SettingRow(stringResource(R.string.set_default_sound), onClick = {
                pickSound.launch(
                    Intent(RingtoneManager.ACTION_RINGTONE_PICKER)
                        .putExtra(RingtoneManager.EXTRA_RINGTONE_TYPE, RingtoneManager.TYPE_ALARM)
                        .putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_DEFAULT, true)
                        .putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_SILENT, false),
                )
            }) { AmberValue(soundName(ctx, settings.sound)) }
            Divider()
            SettingRow(stringResource(R.string.clk_vibrate), onClick = { a.setSettings(settings.copy(vibrate = !settings.vibrate)) }) {
                GlassSwitch(settings.vibrate) { a.setSettings(settings.copy(vibrate = it)) }
            }
            Divider()
            Choice(stringResource(R.string.set_ring_time), settings.ringMinutes,
                listOf(1, 5, 10, 15, 20, 30).map { it to stringResource(R.string.clk_n_min, it) }) { a.setSettings(settings.copy(ringMinutes = it)) }
        }

        Section(stringResource(R.string.set_reliability)) {
            Text(stringResource(R.string.set_reliability_intro), style = MaterialTheme.typography.bodySmall, color = TextDim,
                modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 4.dp))
            ReliabilityItem.entries.forEachIndexed { i, item ->
                if (i > 0) Divider()
                val ok = Reliability.status(ctx, item.item)
                SettingRow(stringResource(item.title), stringResource(item.sub), onClick = { Reliability.open(ctx, item.item) }) {
                    Text(
                        when (ok) {
                            true -> "✓"
                            false -> stringResource(R.string.set_fix)
                            null -> stringResource(R.string.set_check)
                        },
                        style = MaterialTheme.typography.bodyLarge,
                        color = when (ok) {
                            true -> Color(0xFF5CCDA8)
                            false -> Color(0xFFEB5757)
                            null -> Amber
                        },
                    )
                }
            }
            Divider()
            SettingRow(stringResource(R.string.set_test_alarm), stringResource(R.string.set_test_alarm_sub), onClick = a.testAlarm) {
                AmberValue(stringResource(R.string.set_test))
            }
        }

        Section(stringResource(R.string.set_widgets)) {
            SettingRow(stringResource(R.string.set_widgets_open), stringResource(R.string.set_widgets_sub), onClick = a.openWidgets) {}
        }

        Section(stringResource(R.string.set_developer)) {
            SettingRow(stringResource(R.string.island_title), stringResource(R.string.set_island_sub), onClick = a.openIslandTest) {}
        }

        Section(stringResource(R.string.set_about)) {
            SettingRow(stringResource(R.string.set_version), onClick = null) { AmberValue(version) }
            Divider()
            SettingRow(stringResource(R.string.set_photos), stringResource(R.string.set_photos_sub), onClick = a.showCredits) {}
        }
    }
}

/** The checklist rows, in the order they matter. */
private enum class ReliabilityItem(val item: Reliability.Item, val title: Int, val sub: Int) {
    NOTIFICATIONS(Reliability.Item.NOTIFICATIONS, R.string.rel_notif, R.string.rel_notif_sub),
    FULL_SCREEN(Reliability.Item.FULL_SCREEN, R.string.rel_fullscreen, R.string.rel_fullscreen_sub),
    BATTERY(Reliability.Item.BATTERY, R.string.rel_battery, R.string.rel_battery_sub),
    AUTOSTART(Reliability.Item.AUTOSTART, R.string.rel_autostart, R.string.rel_autostart_sub),
    EXACT(Reliability.Item.EXACT_ALARMS, R.string.rel_exact, R.string.rel_exact_sub),
    LIVE(Reliability.Item.LIVE_UPDATES, R.string.rel_live, R.string.rel_live_sub),
}
