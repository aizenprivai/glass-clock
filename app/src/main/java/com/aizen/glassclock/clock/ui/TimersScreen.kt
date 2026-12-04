package com.aizen.glassclock.clock.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aizen.glassclock.R
import com.aizen.glassclock.clock.domain.ClockTimer
import com.aizen.glassclock.clock.domain.Durations
import com.aizen.glassclock.ui.components.glass
import com.aizen.glassclock.ui.theme.Amber
import com.aizen.glassclock.ui.theme.TextDim

/** What the timer screen can ask for. */
class TimerActions(
    val add: (label: String, ms: Long) -> Unit,
    val start: (Int) -> Unit,
    val pause: (Int) -> Unit,
    val reset: (Int) -> Unit,
    val plusMinute: (Int) -> Unit,
    val delete: (Int) -> Unit,
)

/** Timers tab: running/paused timers on glass, then a number pad to start a new one. */
@Composable
fun TimersScreen(timers: List<ClockTimer>, actions: TimerActions) {
    val now by rememberNow(250)
    var adding by remember { mutableStateOf(false) }
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        timers.forEach { t -> TimerCard(t, now, actions) }
        if (timers.isEmpty() || adding) {
            NewTimer(onStart = { label, ms ->
                actions.add(label, ms)
                adding = false
            }, onCancel = if (timers.isEmpty()) null else ({ adding = false }))
        } else {
            Pill(stringResource(R.string.clk_new_timer), Modifier.fillMaxWidth(), primary = true, icon = R.drawable.ic_plus) { adding = true }
        }
    }
}

@Composable
private fun TimerCard(t: ClockTimer, now: Long, a: TimerActions) {
    val left = t.remaining(now)
    Row(Modifier.fillMaxWidth().glass().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(112.dp), contentAlignment = Alignment.Center) {
            ProgressRing(t.progress(now), Modifier.size(112.dp))
            Text(Durations.clock(left), style = heroDigits(if (left >= 3_600_000) 22 else 28))
        }
        Spacer(Modifier.width(16.dp))
        Column(Modifier.weight(1f)) {
            Text(t.label.ifEmpty { stringResource(R.string.clk_timer) }, style = MaterialTheme.typography.titleMedium, color = Color.White)
            Text(
                when (t.state) {
                    ClockTimer.State.RUNNING -> stringResource(R.string.clk_running)
                    ClockTimer.State.PAUSED -> stringResource(R.string.clk_paused)
                    ClockTimer.State.DONE -> stringResource(R.string.clk_timer_done)
                    ClockTimer.State.IDLE -> Durations.clock(t.durationMs)
                },
                style = MaterialTheme.typography.bodyMedium, color = TextDim,
            )
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (t.state == ClockTimer.State.RUNNING) {
                    RoundButton(R.drawable.ic_pause, stringResource(R.string.clk_pause), primary = true, size = 44.dp) { a.pause(t.id) }
                } else {
                    RoundButton(R.drawable.ic_play, stringResource(R.string.clk_resume), primary = true, size = 44.dp) { a.start(t.id) }
                }
                RoundButton(R.drawable.ic_plus, stringResource(R.string.clk_plus_minute), size = 44.dp) { a.plusMinute(t.id) }
                if (t.state == ClockTimer.State.IDLE) {
                    RoundButton(R.drawable.ic_close, stringResource(R.string.clk_delete), size = 44.dp) { a.delete(t.id) }
                } else {
                    RoundButton(R.drawable.ic_reset, stringResource(R.string.clk_reset), size = 44.dp) { a.reset(t.id) }
                }
            }
        }
    }
}

/** Track + amber arc of the elapsed part, drawn in the draw phase. */
@Composable
fun ProgressRing(progress: Float, modifier: Modifier = Modifier) {
    Canvas(modifier) {
        val w = 5.dp.toPx()
        val r = Size(size.width - w, size.height - w)
        val o = Offset(w / 2, w / 2)
        drawArc(Color(0x2EFFFFFF), 0f, 360f, false, o, r, style = Stroke(w))
        drawArc(Amber, -90f, 360f * (1f - progress), false, o, r, style = Stroke(w, cap = StrokeCap.Round))
    }
}

/**
 * Duration entry like a microwave: digits fill from the right (h h m m s s). Presets fill it in
 * one tap.
 */
@Composable
private fun NewTimer(onStart: (String, Long) -> Unit, onCancel: (() -> Unit)?) {
    var digits by remember { mutableStateOf("") }
    var label by remember { mutableStateOf("") }
    val padded = digits.padStart(6, '0')
    val h = padded.substring(0, 2).toInt()
    val m = padded.substring(2, 4).toInt()
    val s = padded.substring(4, 6).toInt()
    val ms = (h * 3600L + m * 60L + s) * 1000L

    Column(Modifier.fillMaxWidth().glass().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(stringResource(R.string.clk_new_timer).uppercase(), style = MaterialTheme.typography.labelMedium, color = TextDim)
        Text(
            buildAnnotatedString {
                fun part(v: Int, unit: String) {
                    withStyle(SpanStyle(color = if (digits.isEmpty()) Color.White.copy(alpha = 0.4f) else Color.White)) { append("%02d".format(v)) }
                    withStyle(SpanStyle(fontSize = 20.sp, letterSpacing = 0.sp, color = TextDim)) { append(unit) }
                }
                part(h, "h ")
                part(m, "m ")
                part(s, "s")
            },
            style = heroDigits(56), modifier = Modifier.align(Alignment.CenterHorizontally),
        )
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(1, 3, 5, 10, 15, 30, 60).forEach { min ->
                Pill(stringResource(R.string.clk_n_min, min)) {
                    digits = if (min >= 60) "%d0000".format(min / 60) else "%d00".format(min)
                }
            }
        }
        val keys = listOf("1", "2", "3", "4", "5", "6", "7", "8", "9", "00", "0", "⌫")
        keys.chunked(3).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                row.forEach { k ->
                    Box(
                        Modifier.weight(1f).aspectRatio(2.2f).clip(RoundedCornerShape(18.dp)).glass(RoundedCornerShape(18.dp))
                            .clickable(role = Role.Button) {
                                digits = when (k) {
                                    "⌫" -> digits.dropLast(1)
                                    else -> (digits + k).trimStart('0').take(6)
                                }
                            },
                        contentAlignment = Alignment.Center,
                    ) { Text(k, style = MaterialTheme.typography.titleLarge, color = Color.White) }
                }
            }
        }
        OutlinedTextField(
            label, { label = it }, singleLine = true,
            placeholder = { Text(stringResource(R.string.clk_label_hint), color = TextDim) },
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = Amber, unfocusedBorderColor = Color(0x33FFFFFF), cursorColor = Amber,
                focusedTextColor = Color.White, unfocusedTextColor = Color.White,
            ),
            modifier = Modifier.fillMaxWidth(),
        )
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            if (onCancel != null) Pill(stringResource(R.string.clk_cancel), Modifier.weight(1f)) { onCancel() }
            Pill(stringResource(R.string.clk_start), Modifier.weight(1f), primary = true, icon = R.drawable.ic_play, enabled = ms > 0) {
                onStart(label.trim(), ms)
                digits = ""
                label = ""
            }
        }
    }
}
