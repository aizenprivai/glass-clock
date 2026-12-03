package com.aizen.glassweather

import android.graphics.Color
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import com.aizen.glassweather.ui.LocalNav
import com.aizen.glassweather.ui.Nav
import com.aizen.glassweather.ui.Screen
import com.aizen.glassweather.ui.cities.CitiesScreen
import com.aizen.glassweather.ui.home.HomeScreen
import com.aizen.glassweather.ui.theme.GlassWeatherTheme
import com.aizen.glassweather.ui.theme.LocalReduceMotion

/** Single activity; everything is Compose. The sky goes edge to edge under the system bars. */
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
        )
        super.onCreate(savedInstanceState)
        val reduce = Settings.Global.getFloat(contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f
        setContent {
            GlassWeatherTheme {
                CompositionLocalProvider(LocalReduceMotion provides reduce) { AppRoot() }
            }
        }
    }
}

/**
 * Home and the city list. The city list slides in from the right; back (or picking a city)
 * slides it away and, after a pick, the pager jumps to that city.
 */
@Composable
private fun AppRoot() {
    var screen by rememberSaveable(stateSaver = ScreenSaver) { mutableStateOf<Screen>(Screen.Home) }
    var jumpTo by rememberSaveable { mutableStateOf<String?>(null) }
    // The page that was showing, so coming back from the city list lands on it again.
    var lastPage by rememberSaveable { mutableStateOf<String?>(null) }
    val nav = remember { Nav { screen = it } }
    fun back() { jumpTo = lastPage; screen = Screen.Home }
    BackHandler(enabled = screen != Screen.Home) { back() }
    CompositionLocalProvider(LocalNav provides nav) {
        AnimatedContent(
            screen,
            transitionSpec = {
                val forward = targetState is Screen.Cities
                (slideInHorizontally(tween(380)) { w -> if (forward) w else -w / 4 } + fadeIn(tween(380))) togetherWith
                    (slideOutHorizontally(tween(380)) { w -> if (forward) -w / 4 else w } + fadeOut(tween(300)))
            },
            label = "screen",
        ) { s ->
            when (s) {
                Screen.Home -> HomeScreen(jumpTo = jumpTo, onJumped = { jumpTo = null }, onPage = { lastPage = it })
                is Screen.Cities -> CitiesScreen(
                    search = s.search,
                    onBack = { back() },
                    onPick = { id -> jumpTo = id; screen = Screen.Home },
                )
            }
        }
    }
}

private val ScreenSaver = androidx.compose.runtime.saveable.Saver<Screen, Int>(
    save = { when (it) { Screen.Home -> 0; is Screen.Cities -> if (it.search) 2 else 1 } },
    restore = { when (it) { 1 -> Screen.Cities(false); 2 -> Screen.Cities(true); else -> Screen.Home } },
)
