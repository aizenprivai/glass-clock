package com.aizen.glassweather.ui.cities

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.aizen.glassweather.data.Geocoding
import com.aizen.glassweather.data.Place
import com.aizen.glassweather.data.Repository
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import java.util.Locale

/** What the city list does; the view model, or a stand-in in tests. */
interface CityActions {
    fun onQuery(q: String)
    fun add(p: Place)
    /** Removes [p] and returns a way to put it back at the same place. */
    fun remove(p: Place): () -> Unit
    fun reorder(list: List<Place>)
    fun weather(p: Place): com.aizen.glassweather.data.Forecast?
}

/** City search (Open-Meteo geocoding, debounced) and the saved list: add, remove/undo, reorder. */
class CitiesViewModel(app: Application) : AndroidViewModel(app), CityActions {
    private val repo = Repository.get(app)
    val saved: StateFlow<List<Place>> = repo.saved

    data class Search(val query: String = "", val results: List<Place> = emptyList(), val busy: Boolean = false, val failed: Boolean = false)

    private val _search = MutableStateFlow(Search())
    val search: StateFlow<Search> = _search
    private var job: Job? = null

    override fun onQuery(q: String) {
        _search.value = _search.value.copy(query = q)
        job?.cancel()
        if (q.trim().length < 2) {
            _search.value = Search(q)
            return
        }
        job = viewModelScope.launch {
            delay(350) // wait for the typing to pause
            _search.value = _search.value.copy(busy = true, failed = false)
            val lang = Locale.getDefault().language.ifBlank { "en" }
            val r = runCatching { Geocoding.search(q, lang) }
            _search.value = _search.value.copy(results = r.getOrDefault(emptyList()), busy = false, failed = r.isFailure)
        }
    }

    override fun add(p: Place) = repo.add(p)

    override fun remove(p: Place): () -> Unit {
        val before = repo.saved.value
        repo.setSaved(before.filterNot { it.id == p.id })
        return { if (repo.saved.value.none { it.id == p.id }) repo.setSaved(before) }
    }

    override fun reorder(list: List<Place>) = repo.setSaved(list)

    override fun weather(p: Place) = repo.cachedForecast(p)
}
