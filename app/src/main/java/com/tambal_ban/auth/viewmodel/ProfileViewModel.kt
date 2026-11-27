package com.tambal_ban.auth.viewmodel
import com.tambal_ban.auth.ui.* 
import com.tambal_ban.auth.viewmodel.* 
import com.tambal_ban.auth.data.* 

import android.app.Application
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.LiveData
import androidx.lifecycle.MutableLiveData
import androidx.lifecycle.viewModelScope
import com.tambal_ban.TambalBanApp
import com.tambal_ban.auth.data.Profile
import com.tambal_ban.auth.data.AuthRepository
import com.tambal_ban.auth.data.ProfileRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

/**
 * ViewModel for Profile-related screens.
 * Avatar completion updates only its URL; text-save success alone closes the edit form.
 */
class ProfileViewModel(application: Application) : AndroidViewModel(application) {

    private val profileRepository: ProfileRepository = (application as TambalBanApp).profileRepository
    private val authRepository: AuthRepository = (application as TambalBanApp).authRepository

    private val _profile = MutableLiveData<Profile?>()
    val profile: LiveData<Profile?> = _profile

    private val _isLoading = MutableLiveData<Boolean>()
    val isLoading: LiveData<Boolean> = _isLoading

    private val _error = MutableLiveData<String?>()
    val error: LiveData<String?> = _error

    private val _isUploading = MutableLiveData<Boolean>()
    val isUploading: LiveData<Boolean> = _isUploading

    private val _avatarUrl = MutableLiveData<String>()
    val avatarUrl: LiveData<String> = _avatarUrl

    private val _isUpdateSuccess = MutableLiveData<Boolean>()
    val isUpdateSuccess: LiveData<Boolean> = _isUpdateSuccess

    private val _isLoggedOut = MutableLiveData<Boolean>()
    val isLoggedOut: LiveData<Boolean> = _isLoggedOut

    val userEmail: String? get() = authRepository.getUserEmail()

    fun getProfile() {
        val userId = authRepository.getUserId() ?: return
        viewModelScope.launch {
            _isLoading.value = true
            val result = profileRepository.getProfile(userId)
            if (result.isSuccess) {
                _profile.value = result.getOrNull()
            } else {
                _error.value = result.exceptionOrNull()?.message
                Log.d("Profile", "error get profile: ${_error.value}")
            }
            _isLoading.value = false
        }
    }

    fun updateProfile(fullName: String, phone: String) {
        val userId = authRepository.getUserId() ?: return
        viewModelScope.launch {
            _isLoading.value = true
            val updates = mapOf(
                "full_name" to fullName,
                "phone" to phone
            )
            val result = profileRepository.updateProfile(userId, updates)
            if (result.isSuccess) {
                _isUpdateSuccess.value = true
                getProfile() // Refresh data
            } else {
                _error.value = result.exceptionOrNull()?.message
            }
            _isLoading.value = false
        }
    }

    fun uploadAvatar(bytes: ByteArray, mimeType: String) {
        val userId = authRepository.getUserId() ?: return
        viewModelScope.launch {
            _isUploading.value = true
            try {
                val url = profileRepository.uploadAvatar(userId, bytes, mimeType).getOrThrow()
                profileRepository.updateProfile(userId, mapOf("avatar_url" to url)).getOrThrow()
                _avatarUrl.value = url
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _error.value = e.message
            } finally {
                _isUploading.value = false
            }
        }
    }

    fun logout() {
        authRepository.logout()
        _isLoggedOut.value = true
    }

    fun isLoggedIn(): Boolean = authRepository.isLoggedIn()
}
