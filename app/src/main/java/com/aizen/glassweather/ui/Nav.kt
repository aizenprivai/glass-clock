package com.aizen.glassweather.ui

import androidx.compose.runtime.staticCompositionLocalOf

/** Screens of the app (no navigation library: two screens are enough). */
sealed interface Screen {
    data object Home : Screen
    /** City list; [search] opens with the search field focused (the "+" button). */
    data class Cities(val search: Boolean) : Screen
}

/** What deep composables (the hero's buttons) can ask of the app. */
class Nav(val open: (Screen) -> Unit)

val LocalNav = staticCompositionLocalOf { Nav {} }
