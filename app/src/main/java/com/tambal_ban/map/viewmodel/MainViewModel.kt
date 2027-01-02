package com.tambal_ban.map.viewmodel
import com.tambal_ban.map.ui.* 
import com.tambal_ban.map.viewmodel.* 

import android.app.Application
import android.location.Location
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.LiveData
import androidx.lifecycle.MutableLiveData
import androidx.lifecycle.viewModelScope
import com.tambal_ban.TambalBanApp
import com.tambal_ban.workshop.data.Workshop
import com.tambal_ban.workshop.data.WorkshopRepository
import com.tambal_ban.workshop.data.matching
import com.tambal_ban.core.location.LocationService
import com.tambal_ban.core.utils.Constants
import com.tambal_ban.core.utils.GeoUtils
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.launch

/**
 * T006: ViewModel for the modernized Home screen.
 * Handles nearby workshops fetching and search state.
 */
class MainViewModel(application: Application) : AndroidViewModel(application) {
    private val repository: WorkshopRepository = (application as TambalBanApp).workshopRepository
    private val locationService: LocationService = LocationService.getInstance(application)

    private val _workshops = MutableLiveData<List<Workshop>>()
    val workshops: LiveData<List<Workshop>> = _workshops

    private val _isLoading = MutableLiveData<Boolean>()
    val isLoading: LiveData<Boolean> = _isLoading

    private val _searchQuery = MutableLiveData<String>()
    val searchQuery: LiveData<String> = _searchQuery

    private val _userLocation = MutableLiveData<Location?>()
    val userLocation: LiveData<Location?> = _userLocation

    private val _error = MutableLiveData<String?>()
    val error: LiveData<String?> = _error

    private val _searchSuggestions = MutableLiveData<List<Workshop>>()
    val searchSuggestions: LiveData<List<Workshop>> = _searchSuggestions

    private var loaded: List<Workshop> = emptyList()
    var onlyWithPhone = false
        set(value) {
            if (field == value) return
            field = value
            publish(loaded)
        }
    var onlyWithHours = false
        set(value) {
            if (field == value) return
            field = value
            publish(loaded)
        }

    private fun publish(list: List<Workshop>) {
        loaded = list
        _workshops.value = list.matching(onlyWithPhone, onlyWithHours)
    }

    /** What was last found around the user, for the search page. */
    var nearby: List<Workshop> = emptyList()
        private set

    /** Distances from where the user is now, for a workshop kept from earlier. */
    fun withDistance(workshop: Workshop): Workshop = workshop.also(::addDistance)

    /** True while [workshops] holds search results instead of what is nearby. */
    var isSearchResult = false
        private set

    private val _searchFlow = MutableStateFlow("")

    init {
        viewModelScope.launch {
            @OptIn(FlowPreview::class)
            _searchFlow
                .debounce(300)
                .filter { it.length >= 2 }
                .distinctUntilChanged()
                .collect { query ->
                    updateSearchSuggestions(query)
                }
        }
    }

    private fun updateSearchSuggestions(query: String) {
        viewModelScope.launch {
            try {
                val list = repository.searchWorkshops(query, getApplication())
                _searchSuggestions.value = list
            } catch (e: Exception) {
                // Silently fail for suggestions
            }
        }
    }

    fun startLocationUpdates() {
        locationService.getLastLocation()
        locationService.requestLocationUpdates()
    }

    fun stopLocationUpdates() {
        locationService.stopLocationUpdates()
    }

    fun getLocationLiveData(): LiveData<Location?> = locationService.location

    fun onLocationUpdated(location: Location?) {
        _userLocation.value = location
        // Fetch workshops when location is updated if the workshop list is empty
        if (!isSearchResult && loaded.isEmpty()) {
            location?.let {
                fetchNearbyWorkshops(it.latitude, it.longitude)
            }
        }
    }

    fun fetchNearbyWorkshops(lat: Double, lon: Double, radiusKm: Int = Constants.RADIUS_3KM) {
        isSearchResult = false
        viewModelScope.launch {
            _isLoading.value = true
            _error.value = null
            try {
                val list = repository.getNearbyWorkshops(
                    lat, 
                    lon, 
                    radiusKm * 10000, 
                    getApplication()
                )
                nearby = list
                publish(list)
            } catch (e: Exception) {
                _error.value = e.message
            } finally {
                _isLoading.value = false
            }
        }
    }

    fun onSearchTextChanged(query: String) {
        _searchFlow.value = query
        if (query.isEmpty()) {
            _userLocation.value?.let {
                fetchNearbyWorkshops(it.latitude, it.longitude)
            }
        }
    }

    fun searchWorkshops(query: String) {
        _searchQuery.value = query
        isSearchResult = true
        viewModelScope.launch {
            _isLoading.value = true
            _error.value = null
            try {
                publish(repository.searchWorkshops(query, getApplication()).onEach(::addDistance))
            } catch (e: Exception) {
                _error.value = e.message
            } finally {
                _isLoading.value = false
            }
        }
    }

    /** Shows one workshop picked from the suggestions. */
    fun showWorkshop(workshop: Workshop) {
        isSearchResult = true
        _error.value = null
        publish(listOf(workshop.also(::addDistance)))
    }

    private fun addDistance(workshop: Workshop) {
        val from = _userLocation.value ?: return
        workshop.distance = GeoUtils.calculateDistance(from.latitude, from.longitude, workshop.lat, workshop.lon)
    }
}
