package com.tambal_ban.workshop.viewmodel
import com.tambal_ban.workshop.ui.*
import com.tambal_ban.workshop.viewmodel.*
import com.tambal_ban.workshop.data.*

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.LiveData
import androidx.lifecycle.MutableLiveData
import androidx.lifecycle.viewModelScope
import com.tambal_ban.TambalBanApp
import com.tambal_ban.core.utils.AnalyticsHelper
import com.tambal_ban.workshop.data.Review
import com.tambal_ban.workshop.data.Workshop
import com.tambal_ban.auth.data.AuthRepository
import com.tambal_ban.workshop.data.ReviewRepository
import com.tambal_ban.workshop.data.WorkshopRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

class WorkshopDetailViewModel(application: Application) : AndroidViewModel(application) {

    private val workshopRepository: WorkshopRepository = (application as TambalBanApp).workshopRepository
    private val reviewRepository: ReviewRepository = (application as TambalBanApp).reviewRepository
    private val authRepository: AuthRepository = (application as TambalBanApp).authRepository

    private val _workshop = MutableLiveData<Workshop?>()
    val workshop: LiveData<Workshop?> = _workshop

    private val _loadState = MutableLiveData<WorkshopDetailLoad>()
    val loadState: LiveData<WorkshopDetailLoad> = _loadState

    private val _uiState = MutableLiveData<WorkshopDetailUIState?>()
    val uiState: LiveData<WorkshopDetailUIState?> = _uiState

    private val _reviews = MutableLiveData<List<Review>>(emptyList())
    val reviews: LiveData<List<Review>> = _reviews

    private val _reviewsLoadFailed = MutableLiveData<Boolean>(false)
    val reviewsLoadFailed: LiveData<Boolean> = _reviewsLoadFailed

    private val _isLoading = MutableLiveData<Boolean>()
    val isLoading: LiveData<Boolean> = _isLoading

    private val _reviewSubmissionResult = MutableLiveData<Result<Unit>>()
    val reviewSubmissionResult: LiveData<Result<Unit>> = _reviewSubmissionResult

    private val _isLoggedIn = MutableLiveData<Boolean>()
    val isLoggedIn: LiveData<Boolean> = _isLoggedIn

    private var requestGeneration = 0L
    private var currentWorkshopId: String? = null
    private var loadJob: Job? = null
    private var reviewsJob: Job? = null

    val pendingWorkshopId: String? get() = currentWorkshopId

    init {
        _isLoggedIn.value = authRepository.isLoggedIn()
    }

    fun loadWorkshop(workshopId: String?) {
        val target = workshopId?.trim()?.takeIf { it.isNotEmpty() }
        requestGeneration++
        val generation = requestGeneration

        reviewsJob?.cancel()
        loadJob?.cancel()

        if (target == null) {
            currentWorkshopId = null
            _loadState.value = WorkshopDetailLoad.NotFound
            clearContentState()
            return
        }

        currentWorkshopId = target
        _isLoading.value = true
        _loadState.value = WorkshopDetailLoad.Loading
        _uiState.value = null
        _workshop.value = null
        _reviews.value = emptyList()
        _reviewsLoadFailed.value = false

        loadJob = viewModelScope.launch {
            try {
                val workshopResult = workshopRepository.getWorkshopById(target)
                if (generation != requestGeneration) return@launch
                if (workshopResult == null) {
                    _workshop.value = null
                    _loadState.value = WorkshopDetailLoad.NotFound
                    return@launch
                }
                _workshop.value = workshopResult
                val uiState = mapToUIState(workshopResult)
                _uiState.value = uiState
                _loadState.value = WorkshopDetailLoad.Content(uiState)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (generation == requestGeneration) {
                    _loadState.value = WorkshopDetailLoad.Error
                }
            } finally {
                if (generation == requestGeneration) {
                    _isLoading.value = false
                }
            }
        }

        reviewsJob = viewModelScope.launch {
            try {
                val reviewsResult = reviewRepository.getReviews(target)
                if (generation != requestGeneration) return@launch
                _reviews.value = reviewsResult.getOrDefault(emptyList())
                _reviewsLoadFailed.value = reviewsResult.isFailure
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (generation == requestGeneration) {
                    _reviews.value = emptyList()
                    _reviewsLoadFailed.value = true
                }
            }
        }
    }

    fun retryLoading() {
        loadWorkshop(currentWorkshopId)
    }

    fun retryReviews() {
        val target = currentWorkshopId ?: return
        reviewsJob?.cancel()
        val generation = requestGeneration
        viewModelScope.launch {
            try {
                val reviewsResult = reviewRepository.getReviews(target)
                if (generation != requestGeneration) return@launch
                _reviews.value = reviewsResult.getOrDefault(emptyList())
                _reviewsLoadFailed.value = reviewsResult.isFailure
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (generation == requestGeneration) {
                    _reviews.value = emptyList()
                    _reviewsLoadFailed.value = true
                }
            }
        }
    }

    private fun clearContentState() {
        _uiState.value = null
        _workshop.value = null
        _reviews.value = emptyList()
        _reviewsLoadFailed.value = false
        _isLoading.value = false
    }

    private fun mapToUIState(workshop: Workshop): WorkshopDetailUIState = WorkshopDetailUIState(
        id = workshop.id,
        name = workshop.name,
        imageUrl = workshop.imageUrl,
        fullAddress = workshop.address?.takeIf { it.isNotBlank() },
        city = workshop.city?.takeIf { it.isNotBlank() },
        province = workshop.province?.takeIf { it.isNotBlank() },
        phoneNumber = workshop.phone?.takeIf { it.isNotBlank() },
        openingHours = workshop.openingHours?.takeIf { it.isNotBlank() }
    )

    fun submitReview(workshopId: String, rating: Int, comment: String) {
        if (!authRepository.isLoggedIn()) {
            _reviewSubmissionResult.value = Result.failure(IllegalStateException("not logged in"))
            return
        }

        viewModelScope.launch {
            _isLoading.value = true
            val userId = authRepository.getUserId()
            val review = Review(
                workshopId = workshopId,
                userId = userId,
                rating = rating,
                comment = comment
            )
            val result = reviewRepository.submitReview(review)
            _reviewSubmissionResult.value = result
            if (result.isSuccess) {
                AnalyticsHelper.logEvent("review_submit")
                _isLoading.value = false
                loadWorkshop(workshopId)
            } else {
                _isLoading.value = false
            }
        }
    }

    fun checkAuth() {
        _isLoggedIn.value = authRepository.isLoggedIn()
    }
}
