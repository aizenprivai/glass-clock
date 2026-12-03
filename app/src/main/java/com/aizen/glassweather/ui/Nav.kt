package com.aizen.glassweather.ui

import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed

/** Screens of the app (no navigation library: a few screens are enough). */
sealed interface Screen {
    data object Home : Screen
    /** City list; [search] opens with the search field focused (the "+" button). */
    data class Cities(val search: Boolean) : Screen
    data object Settings : Screen
    /** One day of one place; [src] is the day count of the card it was opened from (shared-element key). */
    data class Day(val placeId: String, val date: String, val src: Int) : Screen
}

/** What deep composables (the hero's buttons, the day rows) can ask of the app. */
class Nav(val open: (Screen) -> Unit)

val LocalNav = staticCompositionLocalOf { Nav {} }

/** Shared-element scopes of the screen transition; null in previews and tests, where [shared] does nothing. */
@OptIn(ExperimentalSharedTransitionApi::class)
val LocalSharedScope = staticCompositionLocalOf<SharedTransitionScope?> { null }
val LocalAnimatedScope = compositionLocalOf<AnimatedVisibilityScope?> { null }

/** Key shared by a day row and the day screen's header parts. */
fun dayKey(placeId: String, date: String, src: Int, part: String) = "day-$placeId-$date-$src-$part"

/**
 * Flies this element between screens when both show the same [key]. [bounds] for parts whose
 * content differs on each side (they crossfade while the box morphs).
 */
@OptIn(ExperimentalSharedTransitionApi::class)
fun Modifier.shared(key: String, bounds: Boolean = false): Modifier = composed {
    val s = LocalSharedScope.current
    val a = LocalAnimatedScope.current
    if (s == null || a == null) return@composed this
    with(s) {
        val state = rememberSharedContentState(key)
        if (bounds) sharedBounds(state, a) else sharedElement(state, a)
    }
}
