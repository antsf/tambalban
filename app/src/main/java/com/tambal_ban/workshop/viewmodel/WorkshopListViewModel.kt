package com.tambal_ban.workshop.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.LiveData
import androidx.lifecycle.MutableLiveData
import androidx.lifecycle.viewModelScope
import com.tambal_ban.TambalBanApp
import com.tambal_ban.core.location.LocationService
import com.tambal_ban.core.utils.GeoUtils
import com.tambal_ban.workshop.data.Workshop
import com.tambal_ban.workshop.data.WorkshopRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** The server sends every match in one response, so there are no pages: filters and order are applied here. */
class WorkshopListViewModel(application: Application) : AndroidViewModel(application) {

    private val repository: WorkshopRepository = (application as TambalBanApp).workshopRepository
    private val locationService = LocationService.getInstance(application)

    private val _workshops = MutableLiveData<List<Workshop>>(emptyList())
    val workshops: LiveData<List<Workshop>> = _workshops

    private val _isLoading = MutableLiveData<Boolean>()
    val isLoading: LiveData<Boolean> = _isLoading

    private val _error = MutableLiveData<String?>()
    val error: LiveData<String?> = _error

    var onlyWithPhone = false
        set(value) {
            field = value
            showMatches()
        }
    var onlyWithHours = false
        set(value) {
            field = value
            showMatches()
        }

    private var loaded: List<Workshop> = emptyList()
    private var shownQuery = ""
    private var job: Job? = null

    fun fetchAllWorkshops() = load("", 0)

    fun searchWorkshops(query: String) = load(query, 0)

    /** Waits for a pause in the typing. */
    fun onSearchTextChanged(query: String) {
        if (query != shownQuery) load(query, 500)
    }

    private fun load(query: String, waitMillis: Long) {
        job?.cancel() // an older, slower answer must not replace this one
        job = viewModelScope.launch {
            delay(waitMillis)
            shownQuery = query
            loaded = emptyList()
            _error.value = null
            _isLoading.value = true
            showMatches()
            try {
                val found = if (query.isBlank()) repository.getAllWorkshops(getApplication()) else repository.searchWorkshops(query, getApplication())
                loaded = nearestFirst(found)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _error.value = e.message
            }
            _isLoading.value = false
            showMatches()
        }
    }

    private fun nearestFirst(found: List<Workshop>): List<Workshop> {
        val from = locationService.location.value ?: return found
        return found
            .onEach { it.distance = GeoUtils.calculateDistance(from.latitude, from.longitude, it.lat, it.lon) }
            .sortedBy { it.distance }
    }

    private fun showMatches() {
        _workshops.value = loaded.filter {
            (!onlyWithPhone || !it.phone.isNullOrBlank()) && (!onlyWithHours || !it.openingHours.isNullOrBlank())
        }
    }
}
