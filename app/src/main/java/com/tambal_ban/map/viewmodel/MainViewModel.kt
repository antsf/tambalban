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
import com.tambal_ban.core.location.LocationService
import com.tambal_ban.core.utils.Constants
import com.tambal_ban.auth.data.Profile
import com.tambal_ban.auth.data.ProfileRepository
import com.tambal_ban.auth.data.AuthRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.launch

/**
 * T006: ViewModel for the modernized Home screen.
 * Handles nearby workshops fetching and search state.
 */
class MainViewModel(application: Application) : AndroidViewModel(application) {
    private val repository: WorkshopRepository = (application as TambalBanApp).workshopRepository
    private val locationService: LocationService = LocationService.getInstance(application)
    private val profileRepository: ProfileRepository = (application as TambalBanApp).profileRepository
    private val authRepository: AuthRepository = (application as TambalBanApp).authRepository

    private val _userProfile = MutableLiveData<Profile?>()
    val userProfile: LiveData<Profile?> = _userProfile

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

    private val _sheetTitle = MutableLiveData<String>("Tambal Ban Terdekat")
    val sheetTitle: LiveData<String> = _sheetTitle

    private enum class ResultIntent { NEARBY, SEARCH }

    private var resultIntent = ResultIntent.NEARBY
    private var resultGeneration = 0L
    private var suggestionQuery = ""
    private val _searchFlow = MutableStateFlow(0L)

    init {
        viewModelScope.launch {
            @OptIn(FlowPreview::class)
            _searchFlow
                .debounce(300)
                .collect { generation ->
                    val query = suggestionQuery
                    if (generation == _searchFlow.value && query.length >= 2) {
                        updateSearchSuggestions(query, generation)
                    }
                }
        }
        fetchUserProfile()
    }

    fun fetchUserProfile() {
        if (!authRepository.isLoggedIn()) {
            _userProfile.value = null
            return
        }
        
        val userId = authRepository.getUserId() ?: return
        viewModelScope.launch {
            try {
                val result = profileRepository.getProfile(userId)
                if (result.isSuccess) {
                    _userProfile.value = result.getOrNull()
                }
            } catch (e: Exception) {
                // Silently fail for profile in main screen
            }
        }
    }

    private fun updateSearchSuggestions(query: String, generation: Long) {
        viewModelScope.launch {
            if (generation != _searchFlow.value || query != suggestionQuery) return@launch
            try {
                val list = repository.searchWorkshops(query, getApplication())
                if (generation == _searchFlow.value && query == suggestionQuery) {
                    _searchSuggestions.value = list
                }
            } catch (e: CancellationException) {
                throw e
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
        val generation = resultGeneration
        _userLocation.value = location
        if (generation != resultGeneration) return
        // Empty search results still belong to SEARCH; GPS only bootstraps NEARBY.
        if (resultIntent == ResultIntent.NEARBY && _workshops.value.isNullOrEmpty()) {
            location?.let {
                fetchNearbyWorkshops(it.latitude, it.longitude)
            }
        }
    }

    fun fetchNearbyWorkshops(lat: Double, lon: Double, radiusKm: Int = Constants.RADIUS_3KM) {
        val generation = ++resultGeneration
        resultIntent = ResultIntent.NEARBY
        _searchQuery.value = ""
        if (generation != resultGeneration) return
        _sheetTitle.value = "Tambal Ban Terdekat"
        if (generation != resultGeneration) return
        _error.value = null
        if (generation != resultGeneration) return
        _isLoading.value = true
        if (generation != resultGeneration) return
        viewModelScope.launch {
            if (generation != resultGeneration) return@launch
            try {
                val list = repository.getNearbyWorkshops(
                    lat, 
                    lon, 
                    radiusKm * 1000,
                    getApplication()
                )
                if (generation == resultGeneration) _workshops.value = list
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (generation == resultGeneration) _error.value = e.message
            } finally {
                if (generation == resultGeneration) _isLoading.value = false
            }
        }
    }

    fun onSearchTextChanged(query: String) {
        val generation = if (query.isEmpty()) {
            resultIntent = ResultIntent.NEARBY
            ++resultGeneration
        } else {
            resultGeneration
        }
        if (query != suggestionQuery) {
            suggestionQuery = query
            _searchFlow.value++
            _searchSuggestions.value = emptyList()
        }
        if (generation != resultGeneration) return
        if (query.isEmpty()) {
            _searchQuery.value = ""
            if (generation != resultGeneration) return
            _sheetTitle.value = "Tambal Ban Terdekat"
            if (generation != resultGeneration) return
            _error.value = null
            if (generation != resultGeneration) return
            _isLoading.value = false
            if (generation != resultGeneration) return
            _workshops.value = emptyList()
            if (generation != resultGeneration) return
            _userLocation.value?.let {
                fetchNearbyWorkshops(it.latitude, it.longitude)
            }
        }
    }

    fun searchWorkshops(query: String) {
        val generation = ++resultGeneration
        resultIntent = ResultIntent.SEARCH
        _searchQuery.value = query
        if (generation != resultGeneration) return
        _sheetTitle.value = "Hasil Pencarian"
        if (generation != resultGeneration) return
        _error.value = null
        if (generation != resultGeneration) return
        _isLoading.value = true
        if (generation != resultGeneration) return
        viewModelScope.launch {
            if (generation != resultGeneration) return@launch
            try {
                val list = repository.searchWorkshops(query, getApplication())
                if (generation == resultGeneration) _workshops.value = list
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (generation == resultGeneration) _error.value = e.message
            } finally {
                if (generation == resultGeneration) _isLoading.value = false
            }
        }
    }
}
