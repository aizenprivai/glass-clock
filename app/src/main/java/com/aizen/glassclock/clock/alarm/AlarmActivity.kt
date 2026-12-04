package com.aizen.glassclock.clock.alarm

import android.os.Bundle
import android.text.format.DateFormat
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.aizen.glassclock.R
import com.aizen.glassclock.clock.data.ClockStore
import com.aizen.glassclock.clock.ui.Pill
import com.aizen.glassclock.clock.ui.heroDigits
import com.aizen.glassclock.clock.ui.rememberNow
import com.aizen.glassclock.ui.sky.Backdrop
import com.aizen.glassclock.ui.sky.Sky
import com.aizen.glassclock.ui.sky.SkyBackground
import com.aizen.glassclock.ui.sky.SkyTime
import com.aizen.glassclock.ui.theme.GlassClockTheme
import com.aizen.glassclock.ui.theme.LocalReduceMotion
import com.aizen.glassclock.ui.theme.TextDim
import kotlin.math.abs

/**
 * Full-screen ringing screen, over the lock screen. Alarms wake up with a simulated dawn (the sky goes
 * from night through a golden sunrise to day in ~25 s); a finished timer shows the user's background.
 * Closes itself as soon as nothing rings any more (stopped from the notification, timeout...).
 */
class AlarmActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        setShowWhenLocked(true)
        setTurnScreenOn(true)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        val still = android.provider.Settings.Global.getFloat(
            contentResolver, android.provider.Settings.Global.ANIMATOR_DURATION_SCALE, 1f,
        ) == 0f
        setContent {
            GlassClockTheme {
                CompositionLocalProvider(LocalReduceMotion provides still) {
                    val ring by RingService.ringing.collectAsState()
                    val r = ring
                    if (r == null) {
                        LaunchedEffect(Unit) { finish() }
                    } else {
                        RingScreen(r, still)
                    }
                }
            }
        }
    }

    @Composable
    private fun RingScreen(r: RingService.Ring, still: Boolean) {
        val isTimer = r.kind == AlarmScheduler.Kind.TIMER
        val dawn = remember { Animatable(if (still) 1f else 0f) }
        LaunchedEffect(Unit) { if (!still) dawn.animateTo(1f, tween(25_000, easing = LinearEasing)) }
        val p = dawn.value
        val backdrop = remember { Backdrop.load(this) }
        val scene = backdrop.scene()
        val sky = if (isTimer) scene.sky else Sky.CLEAR
        val time = if (isTimer) scene.time else SkyTime(night = 1f - p, golden = 1f - abs(2f * p - 1f), sun = 0.05f + 0.3f * p)
        val now by rememberNow(1000)
        val snooze = remember(r.id) { ClockStore.get(this).alarm(r.id)?.snoozeMinutes ?: 10 }

        Box(Modifier.fillMaxSize()) {
            SkyBackground(sky, time, Modifier.fillMaxSize(), animate = !still)
            Column(
                Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Spacer(Modifier.weight(0.8f))
                Text(
                    stringResource(if (isTimer) R.string.clk_timer_done else R.string.clk_alarm).uppercase(),
                    style = MaterialTheme.typography.labelMedium, color = TextDim,
                )
                Text(DateFormat.getTimeFormat(this@AlarmActivity).format(java.util.Date(now)), style = heroDigits(104))
                if (r.label.isNotEmpty()) {
                    Text(r.label, style = MaterialTheme.typography.headlineSmall, color = Color.White, textAlign = TextAlign.Center)
                }
                Spacer(Modifier.weight(1f))
                Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    if (isTimer) {
                        Pill(stringResource(R.string.clk_plus_minute), Modifier.fillMaxWidth()) {
                            RingService.send(this@AlarmActivity, RingService.ACTION_PLUS_MINUTE)
                        }
                    } else {
                        Pill(stringResource(R.string.clk_snooze_n, snooze), Modifier.fillMaxWidth()) {
                            RingService.send(this@AlarmActivity, RingService.ACTION_SNOOZE)
                        }
                    }
                    Pill(stringResource(R.string.clk_stop), Modifier.fillMaxWidth().height(64.dp), primary = true) {
                        RingService.send(this@AlarmActivity, RingService.ACTION_STOP)
                    }
                }
            }
        }
    }
}
