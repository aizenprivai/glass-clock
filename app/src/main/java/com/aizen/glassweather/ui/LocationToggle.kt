package com.aizen.glassweather.ui

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import com.aizen.glassweather.data.Locator
import com.aizen.glassweather.data.SettingsStore

/**
 * The "current location" switch, shared by the city list and the settings: turning it on asks for
 * the (coarse) location permission first if needed, and only switches on once it is granted.
 */
@Composable
fun rememberLocationToggle(): (Boolean) -> Unit {
    val context = LocalContext.current
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) SettingsStore.update(context) { it.copy(useLocation = true) }
    }
    return { on ->
        if (on && !Locator.hasPermission(context)) ask.launch(Manifest.permission.ACCESS_COARSE_LOCATION)
        else SettingsStore.update(context) { it.copy(useLocation = on) }
    }
}
