package com.tambal_ban.auth.ui

import com.tambal_ban.auth.ui.*
import com.tambal_ban.auth.viewmodel.*
import com.tambal_ban.auth.data.*

import android.content.Intent
import androidx.lifecycle.lifecycleScope
import com.tambal_ban.workshop.ui.SuggestChangeActivity
import kotlinx.coroutines.launch
import android.content.res.Configuration
import android.net.Uri
import android.os.Bundle
import android.view.View
import android.widget.Toast
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.app.AppCompatDelegate
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import coil.load
import com.tambal_ban.BuildConfig
import com.tambal_ban.R
import com.tambal_ban.TambalBanApp
import com.tambal_ban.core.utils.AnalyticsHelper
import com.tambal_ban.databinding.ActivityProfileBinding
import com.tambal_ban.auth.viewmodel.ProfileViewModel
import androidx.core.net.toUri
import com.tambal_ban.workshop.ui.AddWorkshopActivity

/**
 * US2: Profile Activity displaying user information.
 */
class ProfileActivity : com.tambal_ban.core.ui.BaseActivity() {

    private lateinit var binding: ActivityProfileBinding
    private val viewModel: ProfileViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityProfileBinding.inflate(layoutInflater)
        setContentView(binding.root)
        applySafeArea(binding.root)

        setupObservers()
        setupListeners()

        updateThemeToggleUi()
        binding.tvAppVersion.text =
            getString(R.string.app_version, getString(R.string.app_name), BuildConfig.VERSION_NAME, BuildConfig.VERSION_CODE)

        // Pre-fill email from local storage immediately
        viewModel.userEmail?.let {
            binding.tvProfileEmail.text = it
        }
    }

    override fun onResume() {
        super.onResume()
        // Refresh data whenever returning to this screen
        viewModel.getProfile()
    }

    private fun setupObservers() {
        viewModel.profile.observe(this) { profile ->
            if (profile != null) {
                binding.tvProfileName.text = if (profile.fullName.isNullOrEmpty()) "-" else profile.fullName
                binding.tvProfileEmail.text = if (profile.email.isNullOrEmpty()) "-" else profile.email

                val formattedPhone = formatPhoneNumber(profile.phone)
                binding.chipPhone.text = if (formattedPhone.isNullOrEmpty()) "-" else formattedPhone

                if (!profile.avatarUrl.isNullOrEmpty()) {
                    binding.avatarView.loadAvatar(profile.avatarUrl)
                }
            }
        }

        viewModel.isLoading.observe(this) { isLoading ->
            // In a real app, show a progress bar
        }

        viewModel.error.observe(this) { error ->
            if (error != null) {
                Toast.makeText(this, error, Toast.LENGTH_SHORT).show()
            }
        }

        viewModel.isLoggedOut.observe(this) { isLoggedOut ->
            if (isLoggedOut) {
                val intent = Intent(this, LoginActivity::class.java)
                intent.flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
                startActivity(intent)
                finish()
            }
        }
    }

    private fun showMyChanges() {
        lifecycleScope.launch {
            val changes = runCatching { (application as TambalBanApp).apiService.getMyChanges().body() }.getOrNull()
            val rows = changes?.map { change ->
                val title = SuggestChangeActivity.Kind.values().firstOrNull { it.wire == change.kind } ?: SuggestChangeActivity.Kind.DATA
                val status = getString(
                    when (change.status) {
                        "applied" -> R.string.change_applied
                        "partially_applied" -> R.string.change_partial
                        "rejected" -> R.string.change_rejected
                        else -> R.string.change_pending
                    }
                )
                val reason = change.decisionNote?.takeIf { change.status == "rejected" }?.let { "\n" + getString(R.string.change_reason, it) }.orEmpty()
                "${change.name}\n${getString(title.title)} · $status$reason"
            }
            val dialog = MaterialAlertDialogBuilder(this@ProfileActivity)
                .setTitle(R.string.my_changes)
                .setPositiveButton(R.string.dialog_confirm, null)
            when {
                rows == null -> dialog.setMessage(R.string.suggest_load_failed)
                rows.isEmpty() -> dialog.setMessage(R.string.my_changes_empty)
                else -> dialog.setItems(rows.toTypedArray(), null)
            }
            if (!isFinishing) dialog.show()
        }
    }

    private fun setupListeners() {
        binding.toolbar.setNavigationOnClickListener {
            finish()
        }

        binding.btnEditProfile.setOnClickListener {
            val intent = Intent(this, EditProfileActivity::class.java)
            startActivity(intent)
        }

        binding.btnAddWorkshop.setOnClickListener {
            val intent = Intent(this, AddWorkshopActivity::class.java)
            startActivity(intent)
        }

        binding.btnMyChanges.setOnClickListener { showMyChanges() }

        binding.btnRateUs.setOnClickListener {
            openPlayStore()
        }

        binding.btnShareApp.setOnClickListener {
            AnalyticsHelper.logShare()
            shareApp()
        }

        binding.avatarView.setOnEditClickListener {
            val intent = Intent(this, EditProfileActivity::class.java)
            startActivity(intent)
        }

        binding.btnLogout.setOnClickListener {
            MaterialAlertDialogBuilder(this)
                .setTitle(getString(R.string.dialog_logout_title))
                .setMessage(getString(R.string.dialog_logout_message))
                .setPositiveButton(getString(R.string.dialog_confirm)) { _, _ ->
                    AnalyticsHelper.logEvent("logout")
                    viewModel.logout()
                }
                .setNegativeButton(getString(R.string.dialog_cancel), null)
                .show()
        }

        binding.btnThemeToggle.setOnClickListener {
            val prefs = (application as TambalBanApp).authPrefs
            val isDark = isDarkModeActive()
            val newMode = if (isDark) AppCompatDelegate.MODE_NIGHT_NO else AppCompatDelegate.MODE_NIGHT_YES
            prefs.setNightMode(newMode)
            AppCompatDelegate.setDefaultNightMode(newMode)
            updateThemeToggleUi()
            AnalyticsHelper.logEvent("theme_toggle", mapOf("dark_mode" to (!isDark).toString()))
        }
    }

    private fun isDarkModeActive(): Boolean {
        val nightMode = resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK
        return nightMode == Configuration.UI_MODE_NIGHT_YES
    }

    private fun updateThemeToggleUi() {
        val isDark = isDarkModeActive()
        binding.ivThemeIcon.setImageResource(
            if (!isDark) R.drawable.ic_light_mode else R.drawable.ic_dark_mode
        )
        binding.tvThemeLabel.text = if (!isDark) "Tema Terang" else "Tema Gelap"
        binding.switchTheme.isChecked = !isDark
    }

    private fun openPlayStore() {
        val appId = "com.tambal_ban"
//        val intent = Intent(Intent.ACTION_VIEW, Uri.parse("market://details?id=$appId"))
//        try {
//            startActivity(intent)
//        } catch (e: Exception) {
        startActivity(
            Intent(
                Intent.ACTION_VIEW,
                "https://play.google.com/store/apps/details?id=$appId".toUri()
            )
        )
//        }
    }

    private fun shareApp() {
        val shareIntent = Intent(Intent.ACTION_SEND)
        shareIntent.type = "text/plain"
        shareIntent.putExtra(Intent.EXTRA_SUBJECT, "Tambal Ban")
        shareIntent.putExtra(
            Intent.EXTRA_TEXT,
            "Temukan tambal ban terdekat dengan mudah menggunakan Tambal Ban: https://play.google.com/store/apps/details?id=com.tambal_ban"
        )
        startActivity(Intent.createChooser(shareIntent, "Bagikan melalui"))
    }

    private fun formatPhoneNumber(phone: String?): String {
        if (phone == null) return ""
        return when {
            phone.startsWith("+62") -> "0" + phone.substring(3)
            phone.startsWith("62") -> "0" + phone.substring(2)
            else -> phone
        }
    }
}
