package com.tambal_ban.workshop.viewmodel

import androidx.lifecycle.LiveData
import androidx.lifecycle.MutableLiveData
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.tambal_ban.workshop.data.Workshop
import com.tambal_ban.workshop.data.WorkshopRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

class WorkshopListViewModel(application: android.app.Application) : androidx.lifecycle.AndroidViewModel(application) {

    private val repository: com.tambal_ban.workshop.data.WorkshopRepository = 
        (application as com.tambal_ban.TambalBanApp).workshopRepository

    private val _workshops = MutableLiveData<List<Workshop>>(emptyList())
    val workshops: LiveData<List<Workshop>> = _workshops

    private val _isLoading = MutableLiveData<Boolean>()
    val isLoading: LiveData<Boolean> = _isLoading

    private val _isMoreLoading = MutableLiveData<Boolean>()
    val isMoreLoading: LiveData<Boolean> = _isMoreLoading

    private val _error = MutableLiveData<String?>()
    val error: LiveData<String?> = _error

    private var currentPage = 0
    private val pageSize = 10
    private var isLastPage = false
    private var currentLat: Double? = null
    private var currentLon: Double? = null
    private var currentQuery: String? = null
    private var requestGeneration = 0L

    private fun beginRequest(refresh: Boolean): Boolean {
        if (refresh) {
            requestGeneration++
            currentPage = 0
            isLastPage = false
            _isMoreLoading.value = false
            _isLoading.value = true
            _workshops.value = emptyList()
        } else {
            if (isLastPage || _isLoading.value == true || _isMoreLoading.value == true) return false
            _isMoreLoading.value = true
        }
        return true
    }

    fun fetchNearbyWorkshops(lat: Double, lon: Double, radiusMeters: Int, refresh: Boolean = true) {
        val modeChanged = currentQuery != null || currentLat != lat || currentLon != lon
        if (!beginRequest(refresh || modeChanged)) return

        currentLat = lat
        currentLon = lon
        currentQuery = null
        _error.value = null
        val generation = requestGeneration
        val offset = currentPage * pageSize
        
        viewModelScope.launch {
            try {
                val result = repository.getNearbyWorkshops(
                    lat, lon, radiusMeters, getApplication(),
                    limit = pageSize,
                    offset = offset
                )
                if (generation != requestGeneration) return@launch
                
                val currentList = _workshops.value ?: emptyList()
                if (result.isEmpty()) {
                    isLastPage = true
                } else {
                    _workshops.value = currentList + result
                    currentPage++
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (generation == requestGeneration) {
                    _error.value = e.message ?: "An unknown error occurred"
                }
            } finally {
                if (generation == requestGeneration) {
                    _isLoading.value = false
                    _isMoreLoading.value = false
                }
            }
        }
    }

    fun fetchAllWorkshops(refresh: Boolean = true) {
        val modeChanged = currentQuery != null || currentLat != null || currentLon != null
        if (!beginRequest(refresh || modeChanged)) return

        currentQuery = null
        currentLat = null
        currentLon = null
        _error.value = null
        val generation = requestGeneration
        val offset = currentPage * pageSize

        viewModelScope.launch {
            try {
                val result = repository.getAllWorkshops(
                    getApplication(),
                    limit = pageSize,
                    offset = offset
                )
                if (generation != requestGeneration) return@launch

                val currentList = _workshops.value ?: emptyList()
                if (result.isEmpty()) {
                    isLastPage = true
                } else {
                    _workshops.value = currentList + result
                    currentPage++
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (generation == requestGeneration) {
                    _error.value = e.message ?: "An unknown error occurred"
                }
            } finally {
                if (generation == requestGeneration) {
                    _isLoading.value = false
                    _isMoreLoading.value = false
                }
            }
        }
    }

    fun searchWorkshops(query: String, refresh: Boolean = true) {
        if (query.isEmpty()) {
            fetchAllWorkshops(refresh)
            return
        }

        if (!beginRequest(refresh || currentQuery != query)) return

        currentQuery = query
        _error.value = null
        val generation = requestGeneration
        val offset = currentPage * pageSize

        viewModelScope.launch {
            try {
                val result = repository.searchWorkshops(
                    query, getApplication(),
                    limit = pageSize,
                    offset = offset
                )
                if (generation != requestGeneration) return@launch

                val currentList = _workshops.value ?: emptyList()
                if (result.isEmpty()) {
                    isLastPage = true
                } else {
                    _workshops.value = currentList + result
                    currentPage++
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (generation == requestGeneration) {
                    _error.value = e.message ?: "An unknown error occurred"
                }
            } finally {
                if (generation == requestGeneration) {
                    _isLoading.value = false
                    _isMoreLoading.value = false
                }
            }
        }
    }

    fun loadMore() {
        val query = currentQuery
        if (query != null) {
            searchWorkshops(query, refresh = false)
        } else {
            val lat = currentLat
            val lon = currentLon
            if (lat != null && lon != null) {
                fetchNearbyWorkshops(lat, lon, 5000, refresh = false)
            } else {
                fetchAllWorkshops(refresh = false)
            }
        }
    }
}
