package com.aizen.glassclock.clock.ui

import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aizen.glassclock.ui.components.glass
import com.aizen.glassclock.ui.theme.Amber
import com.aizen.glassclock.ui.theme.LocalReduceMotion
import com.aizen.glassclock.ui.theme.TextDim
import com.aizen.glassclock.ui.theme.TextFaint
import kotlinx.coroutines.delay

/** Text colour on amber. */
val OnAmber = Color(0xFF1C1E24)

/** Big thin numbers (the style's hero digits), tabular so they don't jump while counting. */
fun heroDigits(size: Int = 72): TextStyle = TextStyle(
    fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Thin, fontSize = size.sp,
    letterSpacing = (-size / 26f).sp, color = Color.White, fontFeatureSettings = "tnum",
)

/**
 * Wall-clock time in ms, refreshed every [periodMs] (aligned on the period, so a clock ticks on the
 * second). With reduced motion it still ticks, just without frame-rate updates.
 */
@Composable
fun rememberNow(periodMs: Long = 1000): State<Long> = produceState(System.currentTimeMillis(), periodMs) {
    while (true) {
        value = System.currentTimeMillis()
        delay(periodMs - value % periodMs)
    }
}

/** Every frame (for the stopwatch's tenths); every 100 ms when animations are reduced. */
@Composable
fun rememberFrameNow(active: Boolean): State<Long> {
    val reduce = LocalReduceMotion.current
    val state = remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(active, reduce) {
        while (active) {
            if (reduce) delay(100) else withFrameMillis { }
            state.longValue = System.currentTimeMillis()
        }
        state.longValue = System.currentTimeMillis()
    }
    return state
}

/** Pill button: amber fill for the primary action, glass for the others. */
@Composable
fun Pill(
    text: String,
    modifier: Modifier = Modifier,
    primary: Boolean = false,
    @DrawableRes icon: Int? = null,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    val shape = RoundedCornerShape(24.dp)
    val base = modifier.heightIn(min = 48.dp).clip(shape)
    Row(
        (if (primary) base.background(if (enabled) Amber else Amber.copy(alpha = 0.4f)) else base.glass(shape))
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(horizontal = 20.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val color = if (primary) OnAmber else Color.White
        if (icon != null) {
            Icon(painterResource(icon), null, tint = color, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
        }
        Text(text, style = MaterialTheme.typography.labelLarge.copy(fontSize = 15.sp), color = color)
    }
}

/** Round glass (or amber) button with an icon, for play / pause / lap / reset. */
@Composable
fun RoundButton(
    @DrawableRes icon: Int,
    contentDescription: String,
    modifier: Modifier = Modifier,
    primary: Boolean = false,
    size: Dp = 64.dp,
    onClick: () -> Unit,
) {
    val base = modifier.size(size).clip(CircleShape)
    Box(
        (if (primary) base.background(Amber) else base.glass(CircleShape))
            .clickable(role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(painterResource(icon), contentDescription, tint = if (primary) OnAmber else Color.White,
            modifier = Modifier.size(size * 0.4f))
    }
}

/** Small uppercase title above a glass block. */
@Composable
fun Section(title: String?, modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Column(modifier) {
        if (title != null) {
            Text(
                title.uppercase(), style = MaterialTheme.typography.labelMedium, color = TextDim,
                modifier = Modifier.padding(start = 6.dp, top = 14.dp, bottom = 6.dp),
            )
        }
        Column(Modifier.fillMaxWidth().glass(), content = content)
    }
}

@Composable
fun Divider() = HorizontalDivider(Modifier.padding(horizontal = 16.dp), color = Color(0x1AFFFFFF))

/** Row with a title, an optional explanation and something on the right (value, switch...). */
@Composable
fun SettingRow(
    title: String,
    sub: String? = null,
    onClick: (() -> Unit)? = null,
    trailing: @Composable RowScope.() -> Unit = {},
) {
    Row(
        Modifier.fillMaxWidth()
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .heightIn(min = 56.dp).padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge, color = Color.White)
            if (sub != null) Text(sub, style = MaterialTheme.typography.bodySmall, color = TextFaint)
        }
        Spacer(Modifier.width(12.dp))
        trailing()
    }
}

@Composable
fun AmberValue(text: String) = Text(text, style = MaterialTheme.typography.bodyLarge, color = Amber)

@Composable
fun GlassSwitch(on: Boolean, onChange: (Boolean) -> Unit) = Switch(
    on, onChange,
    colors = SwitchDefaults.colors(
        checkedTrackColor = Amber, checkedThumbColor = OnAmber,
        uncheckedTrackColor = Color(0x33FFFFFF), uncheckedThumbColor = Color(0xCCFFFFFF), uncheckedBorderColor = Color.Transparent,
    ),
)

/** Centered message for an empty list, on glass. */
@Composable
fun EmptyCard(title: String, sub: String, modifier: Modifier = Modifier) {
    Column(modifier.fillMaxWidth().glass().padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(title, style = MaterialTheme.typography.titleMedium, color = Color.White, textAlign = TextAlign.Center)
        Spacer(Modifier.height(6.dp))
        Text(sub, style = MaterialTheme.typography.bodyMedium, color = TextDim, textAlign = TextAlign.Center)
    }
}

/** Bottom navigation: a glass bar, the selected tab in amber. */
@Composable
fun GlassNavBar(tabs: List<Pair<Int, String>>, selected: Int, onSelect: (Int) -> Unit, modifier: Modifier = Modifier) {
    Row(
        modifier.fillMaxWidth().glass(RoundedCornerShape(28.dp)).padding(horizontal = 6.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.SpaceEvenly,
    ) {
        tabs.forEachIndexed { i, (icon, label) ->
            val on = i == selected
            Column(
                Modifier.weight(1f).clip(RoundedCornerShape(22.dp))
                    .background(if (on) Color(0x1FFFFFFF) else Color.Transparent)
                    .clickable(role = Role.Tab) { onSelect(i) }
                    .padding(vertical = 8.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Icon(painterResource(icon), label, tint = if (on) Amber else Color.White.copy(alpha = 0.75f),
                    modifier = Modifier.size(22.dp))
                Spacer(Modifier.height(3.dp))
                Text(label, style = MaterialTheme.typography.labelSmall, color = if (on) Amber else TextDim)
            }
        }
    }
}
