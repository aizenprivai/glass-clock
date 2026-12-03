package com.aizen.glassweather

import android.graphics.Color
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.CompositionLocalProvider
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
                CompositionLocalProvider(LocalReduceMotion provides reduce) { HomeScreen() }
            }
        }
    }
}
