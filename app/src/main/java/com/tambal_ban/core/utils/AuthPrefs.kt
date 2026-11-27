package com.tambal_ban.core.utils

import android.content.Context
import android.content.SharedPreferences
import androidx.appcompat.app.AppCompatDelegate
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey

/**
 * Securely manages authentication tokens using EncryptedSharedPreferences.
 * Session writes and conditional invalidation share this instance's monitor.
 * Clearing authentication preserves app-level theme and update preferences.
 */
class AuthPrefs(context: Context) {

    private val masterKey = MasterKey.Builder(context)
        .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
        .build()

    private val sharedPreferences: SharedPreferences = EncryptedSharedPreferences.create(
        context,
        "auth_prefs",
        masterKey,
        EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
        EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
    )

    @Synchronized
    fun saveSession(accessToken: String, refreshToken: String, userId: String, email: String?) {
        sharedPreferences.edit()
            .putString(KEY_ACCESS_TOKEN, accessToken)
            .putString(KEY_REFRESH_TOKEN, refreshToken)
            .putString(KEY_USER_ID, userId)
            .putString(KEY_EMAIL, email)
            .apply()
    }

    @Synchronized
    fun clearIfAccessTokenMatches(accessToken: String?) {
        if (sharedPreferences.getString(KEY_ACCESS_TOKEN, null) == accessToken) {
            clear()
        }
    }

    @Synchronized
    fun saveAccessToken(token: String) {
        sharedPreferences.edit().putString(KEY_ACCESS_TOKEN, token).apply()
    }

    @Synchronized
    fun getAccessToken(): String? {
        return sharedPreferences.getString(KEY_ACCESS_TOKEN, null)
    }

    @Synchronized
    fun saveRefreshToken(token: String) {
        sharedPreferences.edit().putString(KEY_REFRESH_TOKEN, token).apply()
    }

    @Synchronized
    fun getRefreshToken(): String? {
        return sharedPreferences.getString(KEY_REFRESH_TOKEN, null)
    }

    @Synchronized
    fun saveUserId(userId: String) {
        sharedPreferences.edit().putString(KEY_USER_ID, userId).apply()
    }

    @Synchronized
    fun getUserId(): String? {
        return sharedPreferences.getString(KEY_USER_ID, null)
    }

    @Synchronized
    fun saveEmail(email: String) {
        sharedPreferences.edit().putString(KEY_EMAIL, email).apply()
    }

    @Synchronized
    fun getEmail(): String? {
        return sharedPreferences.getString(KEY_EMAIL, null)
    }

    @Synchronized
    fun clear() {
        sharedPreferences.edit()
            .remove(KEY_ACCESS_TOKEN)
            .remove(KEY_REFRESH_TOKEN)
            .remove(KEY_USER_ID)
            .remove(KEY_EMAIL)
            .apply()
    }

    @Synchronized
    fun isLoggedIn(): Boolean {
        return getAccessToken() != null
    }

    fun getNightMode(): Int = sharedPreferences.getInt(KEY_NIGHT_MODE, AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM)

    @Synchronized
    fun setNightMode(mode: Int) {
        sharedPreferences.edit().putInt(KEY_NIGHT_MODE, mode).apply()
    }

    fun getLastUpdatePromptTime(): Long = sharedPreferences.getLong(KEY_LAST_UPDATE_PROMPT, 0L)

    @Synchronized
    fun setLastUpdatePromptTime(time: Long) {
        sharedPreferences.edit().putLong(KEY_LAST_UPDATE_PROMPT, time).apply()
    }

    companion object {
        private const val KEY_ACCESS_TOKEN = "access_token"
        private const val KEY_REFRESH_TOKEN = "refresh_token"
        private const val KEY_USER_ID = "user_id"
        private const val KEY_EMAIL = "user_email"
        private const val KEY_NIGHT_MODE = "night_mode"
        private const val KEY_LAST_UPDATE_PROMPT = "last_update_prompt"
    }
}
