package com.aizen.glassclock.clock.ui

import androidx.core.net.toUri
import android.app.Activity
import android.content.Intent
import android.media.RingtoneManager
import android.net.Uri
import android.text.format.DateFormat
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TimePicker
import androidx.compose.material3.TimePickerDefaults
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import com.aizen.glassclock.R
import com.aizen.glassclock.clock.data.ClockSettings
import com.aizen.glassclock.clock.domain.Alarm
import com.aizen.glassclock.clock.domain.AlarmSchedule
import com.aizen.glassclock.ui.components.glass
import com.aizen.glassclock.ui.theme.Amber
import com.aizen.glassclock.ui.theme.TextDim
import java.time.DayOfWeek
import java.time.ZonedDateTime
import java.time.format.TextStyle
import java.util.Locale

/**
 * New / edit alarm. [alarm] null = new alarm, starting from the user's defaults. Saving hands the
 * result back; the caller stores and arms it.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AlarmEditor(
    alarm: Alarm?,
    defaults: ClockSettings,
    onSave: (Alarm) -> Unit,
    onDelete: (Alarm) -> Unit,
    onCancel: () -> Unit,
    newId: () -> Int,
) {
    val ctx = LocalContext.current
    val start = alarm ?: Alarm(
        id = 0, hour = 7, minute = 0, vibrate = defaults.vibrate, sound = defaults.sound,
        gradualSeconds = defaults.gradualSeconds, snoozeMinutes = defaults.snoozeMinutes,
    )
    val time = rememberTimePickerState(start.hour, start.minute, DateFormat.is24HourFormat(ctx))
    var days by remember { mutableIntStateOf(start.days) }
    var label by remember { mutableStateOf(start.label) }
    var vibrate by remember { mutableStateOf(start.vibrate) }
    var sound by remember { mutableStateOf(start.sound) }
    var snooze by remember { mutableIntStateOf(start.snoozeMinutes) }
    var gradual by remember { mutableIntStateOf(start.gradualSeconds) }
    var skip by remember { mutableStateOf(start.skipDate != null) }

    val pickSound = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { r ->
        if (r.resultCode == Activity.RESULT_OK) {
            val uri: Uri? = r.data?.let { androidx.core.content.IntentCompat.getParcelableExtra(it, RingtoneManager.EXTRA_RINGTONE_PICKED_URI, Uri::class.java) }
            sound = uri?.toString() ?: ""
        }
    }

    fun build(): Alarm {
        val base = start.copy(
            id = if (start.id == 0) newId() else start.id,
            hour = time.hour, minute = time.minute, days = days, label = label.trim(), enabled = true,
            vibrate = vibrate, sound = sound, snoozeMinutes = snooze, gradualSeconds = gradual, skipDate = null,
        )
        // "Skip the next one": the date of the next ring, computed with the new settings.
        val skipDate = if (skip && days != 0) AlarmSchedule.next(base, ZonedDateTime.now())?.toLocalDate() else null
        return base.copy(skipDate = skipDate)
    }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Box(Modifier.fillMaxWidth().glass().padding(vertical = 16.dp), contentAlignment = Alignment.Center) {
            TimePicker(
                time,
                colors = TimePickerDefaults.colors(
                    clockDialColor = Color(0x22FFFFFF), selectorColor = Amber, containerColor = Color.Transparent,
                    periodSelectorSelectedContainerColor = Amber, periodSelectorSelectedContentColor = OnAmber,
                    periodSelectorUnselectedContentColor = Color.White, periodSelectorBorderColor = Color(0x33FFFFFF),
                    timeSelectorSelectedContainerColor = Amber.copy(alpha = 0.25f), timeSelectorSelectedContentColor = Amber,
                    timeSelectorUnselectedContainerColor = Color(0x22FFFFFF), timeSelectorUnselectedContentColor = Color.White,
                    clockDialSelectedContentColor = OnAmber, clockDialUnselectedContentColor = Color.White,
                ),
            )
        }

        Section(stringResource(R.string.clk_repeat)) {
            Row(Modifier.fillMaxWidth().padding(12.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                DayOfWeek.entries.forEach { d ->
                    val on = days and Alarm.bit(d) != 0
                    Box(
                        Modifier.weight(1f).aspectRatio(1f).clip(CircleShape)
                            .background(if (on) Amber else Color(0x22FFFFFF))
                            .clickable(role = Role.Checkbox) { days = days xor Alarm.bit(d) },
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(d.getDisplayName(TextStyle.NARROW, Locale.getDefault()), style = MaterialTheme.typography.labelLarge,
                            color = if (on) OnAmber else Color.White)
                    }
                }
            }
            Text(daysText(ctx, days), style = MaterialTheme.typography.bodySmall, color = TextDim,
                modifier = Modifier.padding(start = 16.dp, bottom = 12.dp))
        }

        Section(stringResource(R.string.clk_details)) {
            OutlinedTextField(
                label, { label = it }, singleLine = true,
                placeholder = { Text(stringResource(R.string.clk_label_hint), color = TextDim) },
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = Amber, unfocusedBorderColor = Color(0x33FFFFFF), cursorColor = Amber,
                    focusedTextColor = Color.White, unfocusedTextColor = Color.White,
                ),
                modifier = Modifier.fillMaxWidth().padding(12.dp),
            )
            Divider()
            SettingRow(stringResource(R.string.clk_sound), onClick = {
                pickSound.launch(
                    Intent(RingtoneManager.ACTION_RINGTONE_PICKER)
                        .putExtra(RingtoneManager.EXTRA_RINGTONE_TYPE, RingtoneManager.TYPE_ALARM)
                        .putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_DEFAULT, true)
                        .putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_SILENT, false)
                        .putExtra(RingtoneManager.EXTRA_RINGTONE_EXISTING_URI, com.aizen.glassclock.clock.alarm.Ringer.soundUri(sound)),
                )
            }) { AmberValue(soundName(ctx, sound)) }
            Divider()
            SettingRow(stringResource(R.string.clk_vibrate), onClick = { vibrate = !vibrate }) { GlassSwitch(vibrate) { vibrate = it } }
            Divider()
            Choice(stringResource(R.string.clk_snooze_length), snooze, listOf(5, 10, 15, 20, 30).map { it to stringResource(R.string.clk_n_min, it) }) { snooze = it }
            Divider()
            Choice(stringResource(R.string.clk_gradual), gradual, gradualOptions()) { gradual = it }
            if (days != 0) {
                Divider()
                SettingRow(stringResource(R.string.clk_skip_next), stringResource(R.string.clk_skip_next_sub), onClick = { skip = !skip }) {
                    GlassSwitch(skip) { skip = it }
                }
            }
        }

        Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            if (alarm != null) Pill(stringResource(R.string.clk_delete), Modifier.weight(1f)) { onDelete(alarm) }
            else Pill(stringResource(R.string.clk_cancel), Modifier.weight(1f)) { onCancel() }
            Pill(stringResource(R.string.clk_save), Modifier.weight(1f), primary = true) { onSave(build()) }
        }
    }
}

@Composable
fun gradualOptions() = listOf(
    0 to stringResource(R.string.clk_off),
    15 to stringResource(R.string.clk_n_sec, 15),
    30 to stringResource(R.string.clk_n_sec, 30),
    60 to stringResource(R.string.clk_n_min, 1),
    120 to stringResource(R.string.clk_n_min, 2),
    300 to stringResource(R.string.clk_n_min, 5),
)

/** Name of a ringtone ("Default" when none is chosen). */
fun soundName(c: android.content.Context, sound: String): String {
    if (sound.isEmpty()) return c.getString(R.string.clk_default_sound)
    return runCatching { RingtoneManager.getRingtone(c, sound.toUri())?.getTitle(c) }.getOrNull()
        ?: c.getString(R.string.clk_default_sound)
}

/** A row showing the current choice; tapping it drops the options down under it. */
@Composable
fun <T> Choice(title: String, value: T, options: List<Pair<T, String>>, onPick: (T) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        SettingRow(title, onClick = { open = true }) { AmberValue(options.firstOrNull { it.first == value }?.second ?: "") }
        DropdownMenu(open, onDismissRequest = { open = false }, modifier = Modifier.align(Alignment.TopEnd)) {
            options.forEach { (v, l) ->
                DropdownMenuItem(
                    text = { Text(l, color = if (v == value) Amber else Color.Unspecified) },
                    onClick = {
                        open = false
                        onPick(v)
                    },
                )
            }
        }
    }
}
