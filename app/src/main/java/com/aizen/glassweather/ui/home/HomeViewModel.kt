package com.aizen.glassweather.ui.home

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.aizen.glassweather.data.AirQuality
import com.aizen.glassweather.data.Forecast
import com.aizen.glassweather.data.Locator
import com.aizen.glassweather.data.Place
import com.aizen.glassweather.data.Repository
import com.aizen.glassweather.data.UpdateCheck
import com.aizen.glassweather.data.SettingsStore
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch

/** Weather of one page. [forecast] may be a cached snapshot while [loading]. */
data class PageState(
    val place: Place,
    val forecast: Forecast? = null,
    val air: AirQuality? = null,
    val loading: Boolean = false,
    /** Last refresh failed (offline…); the cached forecast, if any, is still shown. */
    val failed: Boolean = false,
)

data class HomeState(
    val pages: List<PageState> = emptyList(),
    /** The "my location" page is wanted but permission is missing. */
    val needsPermission: Boolean = false,
    /** Waiting for the first position fix (no last known place yet). */
    val locating: Boolean = false,
)

/**
 * Builds the pages (my location first, then saved cities), shows cached weather immediately
 * and refreshes stale snapshots from the network.
 */
class HomeViewModel(app: Application) : AndroidViewModel(app) {

    private val repo = Repository.get(app)
    private val _state = MutableStateFlow(HomeState())
    val state: StateFlow<HomeState> = _state

    /** Current place resolved this session (null until located). */
    private val current = MutableStateFlow(repo.lastCurrent())
    private val permission = MutableStateFlow(Locator.hasPermission(app))
    private val locating = MutableStateFlow(false)
    private val pageData = MutableStateFlow<Map<String, PageState>>(emptyMap())

    private val _update = MutableStateFlow<UpdateCheck.Update?>(null)
    /** A newer release to offer (not dismissed), or null. */
    val update: StateFlow<UpdateCheck.Update?> = _update
    private val versionCode = runCatching { app.packageManager.getPackageInfo(app.packageName, 0).longVersionCode }.getOrDefault(Long.MAX_VALUE)

    init {
        viewModelScope.launch {
            combine(
                SettingsStore.get(app), repo.saved, current, permission, combine(locating, pageData) { l, d -> l to d },
            ) { settings, saved, cur, perm, (loc, data) ->
                val places = places(settings.useLocation, perm, cur, saved)
                HomeState(
                    pages = places.map { p -> data[p.id]?.copy(place = p) ?: PageState(p, repo.cachedForecast(p), repo.cachedAir(p)) },
                    needsPermission = settings.useLocation && !perm,
                    locating = settings.useLocation && perm && cur == null && loc,
                )
            }.collect { _state.value = it }
        }
        refreshAll(force = false)
        checkUpdate()
        // Cities added from the city list get their weather right away.
        viewModelScope.launch {
            repo.saved.drop(1).collect { list -> list.filter { it.id !in pageData.value }.forEach { refresh(it, false) } }
        }
    }

    private fun places(
        useLocation: Boolean = SettingsStore.current(getApplication()).useLocation,
        perm: Boolean = permission.value,
        cur: Place? = current.value,
        saved: List<Place> = repo.saved.value,
    ): List<Place> = buildList {
        if (useLocation && perm && cur != null) add(cur)
        addAll(saved)
    }

    /** At most every 6 h, when the app opens; silent offline. */
    fun checkUpdate() {
        val app = getApplication<Application>()
        if (!SettingsStore.current(app).updateCheck) return
        viewModelScope.launch {
            val u = UpdateCheck.check(app, versionCode)
            _update.value = u?.takeIf { it.code > UpdateCheck.dismissed(app) }
        }
    }

    fun dismissUpdate() {
        _update.value?.let { UpdateCheck.dismiss(getApplication(), it.code) }
        _update.value = null
    }

    fun onPermissionChanged() {
        val granted = Locator.hasPermission(getApplication())
        if (granted != permission.value) {
            permission.value = granted
            if (granted) refreshAll(false)
        }
    }

    /** Re-locate, then refresh every page (network only when the cache is stale or [force]). */
    fun refreshAll(force: Boolean) {
        viewModelScope.launch {
            if (permission.value && SettingsStore.current(getApplication()).useLocation) {
                locating.value = true
                repo.locate()?.let { current.value = it }
                locating.value = false
            }
            places().forEach { refresh(it, force) }
        }
    }

    fun refresh(place: Place, force: Boolean) {
        viewModelScope.launch {
            update(place) { it.copy(loading = true) }
            val f = runCatching { repo.forecast(place, force) }
            update(place) { it.copy(forecast = f.getOrNull() ?: it.forecast, failed = f.isFailure, loading = false) }
            runCatching { repo.air(place, force) }.onSuccess { a -> update(place) { it.copy(air = a) } }
        }
    }

    private fun update(place: Place, f: (PageState) -> PageState) {
        val map = pageData.value
        val old = map[place.id] ?: PageState(place, repo.cachedForecast(place), repo.cachedAir(place))
        pageData.value = map + (place.id to f(old))
    }
}
