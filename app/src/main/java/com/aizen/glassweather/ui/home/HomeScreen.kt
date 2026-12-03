package com.aizen.glassweather.ui.home

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import android.text.format.DateFormat
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.aizen.glassweather.R
import com.aizen.glassweather.data.Forecast
import com.aizen.glassweather.data.SettingsStore
import com.aizen.glassweather.data.Units
import com.aizen.glassweather.data.Wmo
import com.aizen.glassweather.ui.components.Format
import com.aizen.glassweather.ui.components.WeatherIcon
import com.aizen.glassweather.ui.components.glass
import com.aizen.glassweather.ui.sky.SkyBackground
import com.aizen.glassweather.ui.sky.SkyTime
import com.aizen.glassweather.ui.theme.Amber
import com.aizen.glassweather.ui.theme.LocalReduceMotion
import com.aizen.glassweather.ui.theme.TextDim
import com.aizen.glassweather.ui.theme.TextFaint

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun HomeScreen(vm: HomeViewModel = viewModel()) {
    val context = LocalContext.current
    val state by vm.state.collectAsStateWithLifecycle()
    val settings by SettingsStore.get(context).collectAsStateWithLifecycle()

    val askLocation = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { vm.onPermissionChanged() }
    val prefs = remember { context.getSharedPreferences("ui", 0) }
    LaunchedEffect(state.needsPermission) {
        // Ask once by ourselves; afterwards only from the button.
        if (state.needsPermission && !prefs.getBoolean("asked_location", false)) {
            prefs.edit().putBoolean("asked_location", true).apply()
            askLocation.launch(Manifest.permission.ACCESS_COARSE_LOCATION)
        }
    }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        vm.onPermissionChanged()
        vm.refreshAll(force = false)
    }

    val pages = state.pages
    val pager = rememberPagerState { maxOf(1, pages.size) }
    val page = pages.getOrNull(pager.currentPage.coerceAtMost(pages.lastIndex.coerceAtLeast(0)))
    val f = page?.forecast

    Box(Modifier.fillMaxSize().background(Color(0xFF2C6FB8))) {
        // Sky of the visible page; crossfades when swiping to another city or the weather changes.
        val skyKey = f?.let { SkyKey.of(it) } ?: SkyKey(Wmo.Sky.PARTLY, SkyTime(0f, 0f), 0.5f, 10f)
        Crossfade(skyKey, animationSpec = tween(900), label = "sky") { k ->
            SkyBackground(k.sky, k.time, Modifier.fillMaxSize(), intensity = k.intensity, wind = k.wind, animate = settings.animations)
        }

        when {
            pages.isEmpty() && state.needsPermission -> PermissionView(
                onAllow = { askLocation.launch(Manifest.permission.ACCESS_COARSE_LOCATION) },
                onSettings = {
                    context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null)))
                },
            )
            pages.isEmpty() -> Centered {
                CircularProgressIndicator(color = Color.White)
                Spacer(Modifier.height(16.dp))
                Text(stringResource(R.string.locating), color = Color.White)
            }
            else -> HorizontalPager(pager, Modifier.fillMaxSize(), key = { pages.getOrNull(it)?.place?.id ?: it }) { i ->
                pages.getOrNull(i)?.let { p ->
                    PageContent(p, settings.units, onRefresh = { vm.refresh(p.place, force = true) })
                }
            }
        }

        if (pages.size > 1) PageDots(pages.size, pager.currentPage, Modifier.align(Alignment.TopCenter).statusBarsPadding().padding(top = 6.dp))
    }
}

/** What the sky shows; discrete enough that crossfades happen on real changes only. */
private data class SkyKey(val sky: Wmo.Sky, val time: SkyTime, val intensity: Float, val wind: Float) {
    companion object {
        fun of(f: Forecast): SkyKey {
            val today = f.today()
            val t = SkyTime.of(System.currentTimeMillis(), today?.sunrise ?: 0, today?.sunset ?: 0)
            // Round so a re-fetch with the same weather doesn't trigger a crossfade.
            val rounded = SkyTime(Math.round(t.night * 10) / 10f, Math.round(t.golden * 10) / 10f, Math.round(t.sun * 20) / 20f)
            return SkyKey(Wmo.sky(f.current.code), rounded, Wmo.intensity(f.current.code), Math.round(f.current.windSpeed / 5) * 5f)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun PageContent(p: PageState, units: Units, onRefresh: () -> Unit) {
    val context = LocalContext.current
    val system24 = remember { DateFormat.is24HourFormat(context) }
    val f = p.forecast
    if (f == null) {
        Centered {
            if (p.loading || !p.failed) {
                CircularProgressIndicator(color = Color.White)
                Spacer(Modifier.height(16.dp))
                Text(stringResource(R.string.loading), color = Color.White)
            } else {
                Text(stringResource(R.string.load_error), color = Color.White, style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(16.dp))
                Button(onClick = onRefresh, colors = ButtonDefaults.buttonColors(containerColor = Color.White.copy(alpha = 0.9f))) {
                    Text(stringResource(R.string.retry), color = Color(0xFF1C2230))
                }
            }
        }
        return
    }
    val list = rememberLazyListState()
    val name = p.place.name.ifBlank { stringResource(R.string.my_location) }
    Box(Modifier.fillMaxSize()) {
        PullToRefreshBox(isRefreshing = p.loading, onRefresh = onRefresh, modifier = Modifier.fillMaxSize()) {
            val insets = WindowInsets.statusBars.asPaddingValues()
            val nav = WindowInsets.navigationBars.asPaddingValues()
            LazyColumn(
                state = list,
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(
                    start = 16.dp, end = 16.dp,
                    top = insets.calculateTopPadding() + 24.dp,
                    bottom = nav.calculateBottomPadding() + 24.dp,
                ),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                item(key = "hero") { Hero(p, name, units, list) }
                item(key = "hourly") { HourlyCard(f, units, system24, Modifier.appear(0)) }
                item(key = "daily") { DailyCard(f, units, system24, Modifier.appear(1)) }
                item(key = "credit") {
                    Text(stringResource(R.string.credit), style = MaterialTheme.typography.bodySmall, color = TextFaint,
                        textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(top = 8.dp))
                }
            }
        }
        // Compact bar once the big temperature has scrolled away.
        val compact by remember { derivedStateOf { list.firstVisibleItemIndex > 0 || list.firstVisibleItemScrollOffset > 600 } }
        AnimatedVisibility(
            compact, Modifier.align(Alignment.TopCenter),
            enter = slideInVertically { -it } + fadeIn(), exit = slideOutVertically { -it } + fadeOut(),
        ) {
            Row(
                Modifier.fillMaxWidth().glass(androidx.compose.foundation.shape.RoundedCornerShape(bottomStart = 20.dp, bottomEnd = 20.dp))
                    .statusBarsPadding().padding(horizontal = 20.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(name, style = MaterialTheme.typography.titleMedium, color = Color.White, modifier = Modifier.weight(1f), maxLines = 1)
                WeatherIcon(f.current.code, f.current.isDay, 24.dp)
                Spacer(Modifier.size(8.dp))
                Text(units.temp(f.current.temperature), style = MaterialTheme.typography.titleLarge, color = Color.White)
            }
        }
    }
}

/** Place, big temperature (counts up), condition; fades and shrinks as the list scrolls. */
@Composable
private fun Hero(p: PageState, name: String, units: Units, list: LazyListState) {
    val f = p.forecast ?: return
    val context = LocalContext.current
    val target = Math.round(units.tempValue(f.current.temperature)).toInt()
    val reduce = LocalReduceMotion.current
    val counter = remember { Animatable(if (reduce) target.toFloat() else (target - 12).toFloat()) }
    LaunchedEffect(target) {
        if (reduce) counter.snapTo(target.toFloat()) else counter.animateTo(target.toFloat(), tween(1100, easing = FastOutSlowInEasing))
    }
    val today = f.today()
    Column(
        Modifier.fillMaxWidth().padding(bottom = 8.dp).graphicsLayer {
            // Parallax: the hero lags, fades and shrinks a little while scrolling.
            val off = if (list.firstVisibleItemIndex == 0) list.firstVisibleItemScrollOffset.toFloat() else size.height
            val k = (off / size.height.coerceAtLeast(1f)).coerceIn(0f, 1f)
            translationY = off * 0.45f
            alpha = 1f - k
            scaleX = 1f - 0.08f * k
            scaleY = 1f - 0.08f * k
        },
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (p.place.isCurrent) Text("➤ ", color = Amber, style = MaterialTheme.typography.titleMedium)
            Text(name, style = MaterialTheme.typography.headlineSmall, color = Color.White)
        }
        Text(
            if (p.failed) stringResource(R.string.offline)
            else stringResource(R.string.updated_ago, Format.ago(context, f.fetchedAt)),
            style = MaterialTheme.typography.bodySmall, color = if (p.failed) Amber else TextDim,
        )
        Spacer(Modifier.height(10.dp))
        WeatherIcon(f.current.code, f.current.isDay, 84.dp, animated = true)
        Text("${Math.round(counter.value)}°", style = MaterialTheme.typography.displayLarge, color = Color.White)
        Text(stringResource(Wmo.label(f.current.code)), style = MaterialTheme.typography.titleLarge, color = Color.White)
        Spacer(Modifier.height(4.dp))
        if (today != null) {
            Text(stringResource(R.string.hi_lo, units.temp(today.max), units.temp(today.min)),
                style = MaterialTheme.typography.bodyLarge, color = TextDim)
        }
        Text(stringResource(R.string.feels_like, units.temp(f.current.apparent)),
            style = MaterialTheme.typography.bodyLarge, color = TextDim)
        Spacer(Modifier.height(18.dp))
    }
}

/** Cards slide up and fade in one after the other the first time they're shown. */
internal fun Modifier.appear(index: Int): Modifier = composed {
    val reduce = LocalReduceMotion.current
    val a = remember { Animatable(if (reduce) 1f else 0f) }
    LaunchedEffect(Unit) {
        if (reduce) return@LaunchedEffect
        kotlinx.coroutines.delay(150L + index * 110L)
        a.animateTo(1f, tween(650, easing = FastOutSlowInEasing))
    }
    graphicsLayer {
        alpha = a.value
        translationY = (1f - a.value) * 60.dp.toPx()
    }
}

@Composable
private fun PageDots(count: Int, current: Int, modifier: Modifier) {
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        repeat(count) { i ->
            Box(Modifier.size(if (i == current) 7.dp else 6.dp).clip(CircleShape)
                .background(if (i == current) Color.White else Color(0x66FFFFFF)))
        }
    }
}

@Composable
private fun Centered(content: @Composable () -> Unit) {
    Column(
        Modifier.fillMaxSize().padding(32.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) { content() }
}

@Composable
private fun PermissionView(onAllow: () -> Unit, onSettings: () -> Unit) {
    Centered {
        Column(Modifier.glass().padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            WeatherIcon(2, true, 72.dp, animated = true)
            Spacer(Modifier.height(12.dp))
            Text(stringResource(R.string.perm_title), style = MaterialTheme.typography.titleLarge, color = Color.White, textAlign = TextAlign.Center)
            Spacer(Modifier.height(8.dp))
            Text(stringResource(R.string.perm_body), style = MaterialTheme.typography.bodyMedium, color = TextDim, textAlign = TextAlign.Center)
            Spacer(Modifier.height(20.dp))
            Button(onClick = onAllow, colors = ButtonDefaults.buttonColors(containerColor = Amber)) {
                Text(stringResource(R.string.perm_button), color = Color(0xFF1C1E24))
            }
            OutlinedButton(onClick = onSettings) { Text(stringResource(R.string.open_settings), color = Color.White) }
        }
    }
}
