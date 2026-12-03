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
import androidx.compose.foundation.layout.navigationBarsPadding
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.aizen.glassweather.ui.components.LocalRain
import com.aizen.glassweather.ui.LocalNav
import com.aizen.glassweather.ui.Screen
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
fun HomeScreen(vm: HomeViewModel = viewModel(), jumpTo: String? = null, onJumped: () -> Unit = {}, onPage: (String) -> Unit = {}) {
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
    // Coming back from the city list on a chosen city: show its page.
    LaunchedEffect(jumpTo, pages.map { it.place.id }) {
        val i = pages.indexOfFirst { it.place.id == jumpTo }
        if (jumpTo != null && i >= 0) {
            pager.scrollToPage(i)
            onJumped()
        }
    }
    LaunchedEffect(page?.place?.id) { page?.place?.id?.let(onPage) }
    val nav = LocalNav.current

    Box(Modifier.fillMaxSize().background(Color(0xFF2C6FB8))) {
        // Sky of the visible page; crossfades when swiping to another city or the weather changes.
        val skyKey = f?.let { SkyKey.of(it) } ?: SkyKey(Wmo.Sky.PARTLY, SkyTime(0f, 0f), 0.5f, 10f)
        Crossfade(skyKey, animationSpec = tween(900), label = "sky") { k ->
            SkyBackground(k.sky, k.time, Modifier.fillMaxSize(), intensity = k.intensity, wind = k.wind, animate = settings.animations)
        }

        when {
            pages.isEmpty() && state.needsPermission -> PermissionView(
                onAllow = { askLocation.launch(Manifest.permission.ACCESS_COARSE_LOCATION) },
                onCity = { nav.open(Screen.Cities(search = true)) },
                onSettings = {
                    context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null)))
                },
            )
            pages.isEmpty() && !settings.useLocation -> Centered {
                Column(Modifier.glass().padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(stringResource(R.string.no_places), style = MaterialTheme.typography.bodyLarge, color = Color.White, textAlign = TextAlign.Center)
                    Spacer(Modifier.height(16.dp))
                    Button(onClick = { nav.open(Screen.Cities(search = true)) }, colors = ButtonDefaults.buttonColors(containerColor = Amber)) {
                        Text(stringResource(R.string.add_city), color = Color(0xFF1C1E24))
                    }
                }
            }
            pages.isEmpty() -> Centered {
                CircularProgressIndicator(color = Color.White)
                Spacer(Modifier.height(16.dp))
                Text(stringResource(R.string.locating), color = Color.White)
            }
            else -> HorizontalPager(pager, Modifier.fillMaxSize(), key = { pages.getOrNull(it)?.place?.id ?: it }) { i ->
                pages.getOrNull(i)?.let { p ->
                    CompositionLocalProvider(LocalRain provides rainOf(p)) {
                        PageContent(p, settings.units, onRefresh = { vm.refresh(p.place, force = true) }, pageCount = pages.size, pageIndex = i)
                    }
                }
            }
        }

        val update by vm.update.collectAsStateWithLifecycle()
        AnimatedVisibility(
            update != null, Modifier.align(Alignment.BottomCenter),
            enter = slideInVertically { it } + fadeIn(), exit = slideOutVertically { it } + fadeOut(),
        ) {
            update?.let { u ->
                UpdateBanner(u.version,
                    onDownload = { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(u.url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) },
                    onLater = { vm.dismissUpdate() })
            }
        }
    }
}

/** "Glass Weather 1.7 is available" over the bottom of the home screen. */
@Composable
internal fun UpdateBanner(version: String, onDownload: () -> Unit, onLater: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().navigationBarsPadding().padding(12.dp).glass().padding(start = 16.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(stringResource(R.string.update_available, version), style = MaterialTheme.typography.bodyMedium,
            color = Color.White, modifier = Modifier.weight(1f))
        androidx.compose.material3.TextButton(onClick = onLater) { Text(stringResource(R.string.update_later), color = TextDim) }
        androidx.compose.material3.TextButton(onClick = onDownload) { Text(stringResource(R.string.update_download), color = Amber) }
    }
}

/** How wet the glass cards look for this page's current weather. */
private fun rainOf(p: PageState): Float {
    val code = p.forecast?.current?.code ?: return 0f
    return when (Wmo.sky(code)) {
        Wmo.Sky.DRIZZLE -> 0.35f
        Wmo.Sky.RAIN -> 0.55f + 0.45f * Wmo.intensity(code)
        Wmo.Sky.STORM -> 1f
        else -> 0f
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
internal fun PageContent(p: PageState, units: Units, onRefresh: () -> Unit, pageCount: Int = 1, pageIndex: Int = 0) {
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
                    top = insets.calculateTopPadding() + 4.dp,
                    bottom = nav.calculateBottomPadding() + 24.dp,
                ),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                item(key = "hero") { Hero(p, name, units, list, pageCount, pageIndex, onRefresh) }
                if (com.aizen.glassweather.data.Nowcast.state(com.aizen.glassweather.data.Nowcast.slots(f)) != com.aizen.glassweather.data.Nowcast.State.Dry) {
                    item(key = "nowcast") { NowcastCard(f, Modifier.appear(0)) }
                }
                item(key = "daily5") { DailyCard(f, units, p.place.id, Modifier.appear(0), days = 5) }
                item(key = "hourly") { HourlyCard(f, units, system24, Modifier.appear(1)) }
                item(key = "tiles") { DetailTiles(f, units, system24, Modifier.appear(2)) }
                p.air?.let { air -> item(key = "air") { AirCard(air, Modifier.appear(3)) } }
                item(key = "daily") { DailyCard(f, units, p.place.id, Modifier.appear(3)) }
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

/**
 * HyperOS-style hero over the sky: actions top-right, a huge ultra-thin temperature that fades
 * towards its base, then the place (with page dots), condition with high/low and the air-quality
 * pill. Lags, fades and shrinks a little as the list scrolls.
 */
@Composable
private fun Hero(
    p: PageState, name: String, units: Units, list: LazyListState,
    pageCount: Int, pageIndex: Int, onRefresh: () -> Unit,
) {
    val f = p.forecast ?: return
    val context = LocalContext.current
    val target = Math.round(units.tempValue(f.current.temperature)).toInt()
    val reduce = LocalReduceMotion.current
    val counter = remember { Animatable(if (reduce) target.toFloat() else (target - 12).toFloat()) }
    LaunchedEffect(target) {
        if (reduce) counter.snapTo(target.toFloat()) else counter.animateTo(target.toFloat(), tween(1100, easing = FastOutSlowInEasing))
    }
    val today = f.today()
    val screenH = LocalConfiguration.current.screenHeightDp.dp
    Column(
        Modifier.fillMaxWidth().height(screenH * 0.56f).graphicsLayer {
            val off = if (list.firstVisibleItemIndex == 0) list.firstVisibleItemScrollOffset.toFloat() else size.height
            val k = (off / size.height.coerceAtLeast(1f)).coerceIn(0f, 1f)
            translationY = off * 0.45f
            alpha = 1f - k
        },
    ) {
        TopActions(onRefresh)
        Spacer(Modifier.height(screenH * 0.06f))
        Row(Modifier.padding(start = 4.dp)) {
            val tempStyle = MaterialTheme.typography.displayLarge.copy(
                fontSize = 148.sp, letterSpacing = (-8).sp, lineHeight = 148.sp,
                brush = Brush.verticalGradient(listOf(Color.White, Color.White.copy(alpha = 0.92f), Color.White.copy(alpha = 0.45f))),
                shadow = Shadow(Color(0x33000000), Offset(0f, 6f), 24f),
            )
            Text("${Math.round(counter.value)}", style = tempStyle)
            Text("°", style = tempStyle.copy(fontSize = 64.sp, lineHeight = 64.sp), modifier = Modifier.padding(top = 18.dp))
        }
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(start = 8.dp)) {
            Text(name, style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Medium, shadow = SoftShadow), color = Color.White, maxLines = 1)
        }
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(start = 9.dp, top = 6.dp)) {
            if (p.place.isCurrent) {
                LocationArrow(Modifier.size(10.dp))
                Spacer(Modifier.size(6.dp))
            }
            if (pageCount > 1) PageDots(pageCount, pageIndex, Modifier)
        }
        Spacer(Modifier.height(12.dp))
        val cond = stringResource(Wmo.label(f.current.code))
        Text(
            if (today != null) stringResource(R.string.cond_hi_lo, cond, units.temp(today.max), units.temp(today.min)) else cond,
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Normal, shadow = SoftShadow),
            color = Color.White, modifier = Modifier.padding(start = 8.dp),
        )
        p.air?.aqi?.let { aqi ->
            Spacer(Modifier.height(12.dp))
            AqiPill(aqi, Modifier.padding(start = 6.dp))
        }
        Spacer(Modifier.weight(1f))
        Text(
            if (p.failed) stringResource(R.string.offline)
            else stringResource(R.string.updated_ago, Format.ago(context, f.fetchedAt)) + " · " +
                stringResource(R.string.feels_like, units.temp(f.current.apparent)),
            style = MaterialTheme.typography.bodySmall.copy(shadow = SoftShadow), color = if (p.failed) Amber else TextDim,
            modifier = Modifier.padding(start = 8.dp, bottom = 6.dp),
        )
    }
}

private val SoftShadow = Shadow(Color(0x40000000), Offset(0f, 2f), 8f)

@Composable
private fun TopActions(onRefresh: () -> Unit) {
    val nav = LocalNav.current
    var menu by remember { mutableStateOf(false) }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
        IconButton(onClick = { nav.open(Screen.Cities(search = true)) }) { Icon(Icons.Rounded.Add, stringResource(R.string.add_city), tint = Color.White, modifier = Modifier.size(28.dp)) }
        Box {
            IconButton(onClick = { menu = true }) {
                Icon(Icons.Rounded.MoreVert, stringResource(R.string.more_options), tint = Color.White, modifier = Modifier.size(26.dp))
            }
            DropdownMenu(menu, onDismissRequest = { menu = false }) {
                DropdownMenuItem(text = { Text(stringResource(R.string.manage_cities)) }, onClick = { menu = false; nav.open(Screen.Cities(search = false)) })
                DropdownMenuItem(text = { Text(stringResource(R.string.settings)) }, onClick = { menu = false; nav.open(Screen.Settings) })
                DropdownMenuItem(text = { Text(stringResource(R.string.refresh)) }, onClick = { menu = false; onRefresh() })
            }
        }
    }
}

/** Translucent capsule "AQI 24" with a leaf tinted by the air-quality level. */
@Composable
private fun AqiPill(aqi: Int, modifier: Modifier) {
    val level = com.aizen.glassweather.data.AirQuality.level(aqi)
    val tint = listOf(Color(0xFF7BE495), Color(0xFFB8E06A), Color(0xFFFFD66B), Color(0xFFFFA062), Color(0xFFFF6B6B), Color(0xFFC77DFF))
        .getOrElse(level) { Color(0xFFC77DFF) }
    Row(
        modifier.clip(CircleShape).background(Color(0x33FFFFFF)).padding(horizontal = 12.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Leaf(tint, Modifier.size(14.dp))
        Spacer(Modifier.size(6.dp))
        Text(stringResource(R.string.aqi_short, aqi), style = MaterialTheme.typography.labelLarge, color = Color.White)
    }
}

@Composable
private fun Leaf(color: Color, modifier: Modifier) {
    androidx.compose.foundation.Canvas(modifier) {
        val w = size.width
        val h = size.height
        val path = androidx.compose.ui.graphics.Path().apply {
            moveTo(w * 0.15f, h * 0.9f)
            cubicTo(w * 0.05f, h * 0.35f, w * 0.45f, h * 0.05f, w * 0.95f, h * 0.05f)
            cubicTo(w * 0.95f, h * 0.55f, w * 0.65f, h * 0.95f, w * 0.15f, h * 0.9f)
            close()
        }
        drawPath(path, color)
        drawLine(Color(0x99000000), androidx.compose.ui.geometry.Offset(w * 0.15f, h * 0.9f),
            androidx.compose.ui.geometry.Offset(w * 0.7f, h * 0.35f), strokeWidth = w * 0.08f)
    }
}

/** Small navigation arrow shown when the page is the current location. */
@Composable
private fun LocationArrow(modifier: Modifier) {
    androidx.compose.foundation.Canvas(modifier) {
        val w = size.width
        val h = size.height
        val path = androidx.compose.ui.graphics.Path().apply {
            moveTo(w, 0f); lineTo(w * 0.55f, h); lineTo(w * 0.45f, h * 0.55f); lineTo(0f, h * 0.45f); close()
        }
        drawPath(path, Color.White)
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
private fun PermissionView(onAllow: () -> Unit, onCity: () -> Unit, onSettings: () -> Unit) {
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
            OutlinedButton(onClick = onCity) { Text(stringResource(R.string.choose_city), color = Color.White) }
            androidx.compose.material3.TextButton(onClick = onSettings) { Text(stringResource(R.string.open_settings), color = TextDim) }
        }
    }
}
