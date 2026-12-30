package com.tambal_ban.workshop.viewmodel

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.LiveData
import androidx.lifecycle.MutableLiveData
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import com.tambal_ban.TambalBanApp
import com.tambal_ban.core.location.Area
import com.tambal_ban.core.location.areaAt
import com.tambal_ban.core.utils.GeoUtils
import com.tambal_ban.workshop.data.Workshop
import com.tambal_ban.workshop.data.WorkshopRepository
import com.tambal_ban.workshop.data.WorkshopSubmission
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.math.roundToInt

/** Step 1 settles the pin, step 2 the details. [state] outlives the process: the camera app can push this one out. */
class AddWorkshopViewModel(application: Application, private val state: SavedStateHandle) : AndroidViewModel(application) {

    private val repository: WorkshopRepository = (application as TambalBanApp).workshopRepository

    /** Latitude and longitude; null until the map is close enough to point at one building. */
    var pin: DoubleArray?
        get() = state["pin"]
        private set(value) { state["pin"] = value }
    var photo: Uri?
        get() = state["photo"]
        set(value) { state["photo"] = value }
    var cameraPhoto: Uri?
        get() = state["cameraPhoto"]
        set(value) { state["cameraPhoto"] = value }

    private val _onForm = state.getLiveData("onForm", false)
    val onForm: LiveData<Boolean> = _onForm

    /** A listed workshop close to the pin, to ask whether it is the same one. */
    private val _twin = MutableLiveData<Workshop?>()
    val twin: LiveData<Workshop?> = _twin

    private val _area = MutableLiveData<Area?>()
    val area: LiveData<Area?> = _area

    private val _isLoading = MutableLiveData<Boolean>()
    val isLoading: LiveData<Boolean> = _isLoading

    private val _result = MutableLiveData<Result<Workshop>>()
    val result: LiveData<Result<Workshop>> = _result

    private val notTheSame = mutableSetOf<String>()
    private var lookup: Job? = null
    private var describing: Job? = null

    init {
        if (_onForm.value == true) describe()
    }

    /** [point] is null when the map is too far out, or outside Indonesia. */
    fun movePin(point: DoubleArray?) {
        val old = pin
        // Laying out the map again moves its centre by a hair.
        if (old != null && point != null && metres(old, point[0], point[1]) < 1) return
        pin = point
        _twin.value = null
        _area.value = null
        lookup?.cancel()
        if (point != null) lookup = viewModelScope.launch {
            delay(400)
            _twin.value = nearest(point)
        }
    }

    /** "Lanjut", or "Bukan, lanjut" when a workshop is being asked about. */
    fun next() {
        val point = pin ?: return
        _twin.value?.let { notTheSame += it.id }
        lookup?.cancel()
        lookup = viewModelScope.launch {
            _isLoading.value = true
            try {
                val near = nearest(point)
                _twin.value = near
                if (near == null) {
                    _onForm.value = true
                    describe()
                }
            } finally {
                _isLoading.value = false
            }
        }
    }

    fun backToPin() {
        _onForm.value = false
    }

    fun submit(submission: WorkshopSubmission) {
        if (_isLoading.value == true) return
        _isLoading.value = true
        viewModelScope.launch {
            withTimeoutOrNull(3000) { describing?.join() }
            val area = _area.value
            _result.value = repository.addWorkshop(submission.copy(city = area?.city, province = area?.province), photo, getApplication())
            _isLoading.value = false
        }
    }

    // Before anything is sent, only the rough place (about 100 m) leaves the phone.
    private fun roughly(value: Double) = (value * 1000).roundToInt() / 1000.0

    private fun describe() {
        val point = pin ?: return
        describing = viewModelScope.launch { _area.value = areaAt(getApplication(), roughly(point[0]), roughly(point[1])) }
    }

    private suspend fun nearest(point: DoubleArray): Workshop? =
        repository.getNearbyWorkshops(roughly(point[0]), roughly(point[1]), 200, getApplication())
            .onEach { it.distance = metres(point, it.lat, it.lon) / 1000 }
            .filter { it.distance!! <= 0.1 && it.id !in notTheSame }
            .minByOrNull { it.distance!! }

    private fun metres(point: DoubleArray, lat: Double, lon: Double) = GeoUtils.calculateDistance(point[0], point[1], lat, lon) * 1000
}
