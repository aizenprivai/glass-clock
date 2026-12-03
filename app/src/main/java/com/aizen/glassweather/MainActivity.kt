package com.aizen.glassweather

import android.graphics.Color
import android.content.Intent
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionLayout
import androidx.compose.animation.slideInVertically
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import com.aizen.glassweather.ui.LocalAnimatedScope
import com.aizen.glassweather.ui.LocalNav
import com.aizen.glassweather.ui.LocalSharedScope
import com.aizen.glassweather.ui.day.DayScreen
import com.aizen.glassweather.ui.settings.SettingsScreen
import com.aizen.glassweather.ui.Nav
import com.aizen.glassweather.ui.Screen
import com.aizen.glassweather.ui.cities.CitiesScreen
import com.aizen.glassweather.ui.home.HomeScreen
import com.aizen.glassweather.ui.theme.GlassWeatherTheme
import com.aizen.glassweather.ui.theme.LocalReduceMotion

/** Single activity; everything is Compose. The sky goes edge to edge under the system bars. */
class MainActivity : ComponentActivity() {
    /** Page asked for by a notification tap (consumed by [AppRoot]). */
    private val openPlace = mutableStateOf<String?>(null)

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        intent.getStringExtra(com.aizen.glassweather.work.Schedules.EXTRA_PLACE)?.let { openPlace.value = it }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
        )
        super.onCreate(savedInstanceState)
        com.aizen.glassweather.work.Schedules.sync(this)
        openPlace.value = intent?.getStringExtra(com.aizen.glassweather.work.Schedules.EXTRA_PLACE)
        val reduce = Settings.Global.getFloat(contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f
        setContent {
            GlassWeatherTheme {
                CompositionLocalProvider(LocalReduceMotion provides reduce) { AppRoot(openPlace) }
            }
        }
    }
}

/**
 * Home, the city list and the day detail. The city list slides in from the right; a day opens
 * with its row's icon, name and bar flying into the header. Home keeps its saved state (page,
 * scroll) while another screen shows, so back lands where you were.
 */
@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
private fun AppRoot(openPlace: MutableState<String?> = mutableStateOf(null)) {
    var screen by rememberSaveable(stateSaver = ScreenSaver) { mutableStateOf<Screen>(Screen.Home) }
    var jumpTo by rememberSaveable { mutableStateOf<String?>(null) }
    // The page that was showing, so coming back from the city list lands on it again.
    var lastPage by rememberSaveable { mutableStateOf<String?>(null) }
    val nav = remember { Nav { screen = it } }
    val holder = rememberSaveableStateHolder()
    fun back() { jumpTo = lastPage; screen = Screen.Home }
    BackHandler(enabled = screen != Screen.Home) { back() }
    // A notification was tapped: show that place's page.
    LaunchedEffect(openPlace.value) {
        openPlace.value?.let { id -> jumpTo = id; screen = Screen.Home; openPlace.value = null }
    }
    CompositionLocalProvider(LocalNav provides nav) {
        SharedTransitionLayout {
            CompositionLocalProvider(LocalSharedScope provides this) {
                AnimatedContent(
                    screen,
                    contentKey = { it::class },
                    transitionSpec = {
                        val day = targetState is Screen.Day || initialState is Screen.Day
                        if (day) {
                            val enter = targetState is Screen.Day
                            (fadeIn(tween(350)) + if (enter) slideInVertically(tween(450)) { it / 12 } else fadeIn(tween(0))) togetherWith
                                fadeOut(tween(250))
                        } else {
                            val forward = targetState != Screen.Home
                            (slideInHorizontally(tween(380)) { w -> if (forward) w else -w / 4 } + fadeIn(tween(380))) togetherWith
                                (slideOutHorizontally(tween(380)) { w -> if (forward) -w / 4 else w } + fadeOut(tween(300)))
                        }
                    },
                    label = "screen",
                ) { s ->
                    CompositionLocalProvider(LocalAnimatedScope provides this) {
                        when (s) {
                            Screen.Home -> holder.SaveableStateProvider("home") {
                                HomeScreen(jumpTo = jumpTo, onJumped = { jumpTo = null }, onPage = { lastPage = it })
                            }
                            is Screen.Cities -> CitiesScreen(
                                search = s.search,
                                onBack = { back() },
                                onPick = { id -> jumpTo = id; screen = Screen.Home },
                            )
                            is Screen.Day -> DayScreen(s, onBack = { back() })
                            Screen.Settings -> SettingsScreen(onBack = { back() })
                        }
                    }
                }
            }
        }
    }
}

/** Screens saved as text: "h", "s", "c0"/"c1", "d|placeId|date|src". */
private val ScreenSaver = androidx.compose.runtime.saveable.Saver<Screen, String>(
    save = {
        when (it) {
            Screen.Home -> "h"
            Screen.Settings -> "s"
            is Screen.Cities -> if (it.search) "c1" else "c0"
            is Screen.Day -> "d|${it.placeId}|${it.date}|${it.src}"
        }
    },
    restore = {
        when {
            it == "c0" -> Screen.Cities(false)
            it == "c1" -> Screen.Cities(true)
            it == "s" -> Screen.Settings
            it.startsWith("d|") -> it.split("|").let { p ->
                if (p.size >= 4) Screen.Day(p.subList(1, p.size - 2).joinToString("|"), p[p.size - 2], p.last().toIntOrNull() ?: 16) else Screen.Home
            }
            else -> Screen.Home
        }
    },
)
