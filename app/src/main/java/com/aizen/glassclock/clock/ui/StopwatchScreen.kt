package com.aizen.glassclock.clock.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.aizen.glassclock.R
import com.aizen.glassclock.clock.domain.Durations
import com.aizen.glassclock.clock.domain.Stopwatch
import com.aizen.glassclock.ui.components.glass
import com.aizen.glassclock.ui.theme.TextDim

/** Stopwatch tab: big running time, start/pause, lap, reset; laps with best (green) and worst (red). */
@Composable
fun StopwatchScreen(s: Stopwatch, onStart: () -> Unit, onPause: () -> Unit, onLap: () -> Unit, onReset: () -> Unit) {
    val now by rememberFrameNow(s.running)
    val elapsed = s.elapsed(now)
    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Column(Modifier.fillMaxWidth().glass().padding(vertical = 32.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(Durations.stopwatch(elapsed), style = heroDigits(if (elapsed >= 3_600_000) 56 else 72))
            if (s.laps.isNotEmpty()) {
                Text(
                    stringResource(R.string.clk_lap_n, s.laps.size + 1) + " · " + Durations.stopwatch(elapsed - s.laps.last()),
                    style = MaterialTheme.typography.bodyLarge, color = TextDim,
                )
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
            RoundButton(R.drawable.ic_reset, stringResource(R.string.clk_reset)) { onReset() }
            if (s.running) {
                RoundButton(R.drawable.ic_pause, stringResource(R.string.clk_pause), primary = true, size = 84.dp) { onPause() }
            } else {
                RoundButton(R.drawable.ic_play, stringResource(R.string.clk_start), primary = true, size = 84.dp) { onStart() }
            }
            RoundButton(R.drawable.ic_flag, stringResource(R.string.clk_lap)) { if (s.running) onLap() }
        }
        if (s.laps.isNotEmpty()) {
            val durations = s.lapDurations()
            val best = if (durations.size > 1) durations.min() else -1
            val worst = if (durations.size > 1) durations.max() else -1
            Section(stringResource(R.string.clk_laps)) {
                durations.indices.reversed().forEachIndexed { row, i ->
                    if (row > 0) Divider()
                    val d = durations[i]
                    val color = when (d) {
                        best -> Color(0xFF5CCDA8)
                        worst -> Color(0xFFEB5757)
                        else -> Color.White
                    }
                    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp)) {
                        Text(stringResource(R.string.clk_lap_n, i + 1), style = MaterialTheme.typography.bodyLarge, color = TextDim,
                            modifier = Modifier.weight(1f))
                        Text(Durations.stopwatch(d), style = MaterialTheme.typography.bodyLarge.copy(fontFeatureSettings = "tnum"), color = color,
                            modifier = Modifier.weight(1f))
                        Text(Durations.stopwatch(s.laps[i]), style = MaterialTheme.typography.bodyLarge.copy(fontFeatureSettings = "tnum"), color = TextDim)
                    }
                }
            }
        }
    }
}
