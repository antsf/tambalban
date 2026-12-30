package com.tambal_ban.auth.ui

import com.tambal_ban.auth.ui.*
import com.tambal_ban.auth.viewmodel.*
import com.tambal_ban.auth.data.*

import android.content.Intent
import androidx.lifecycle.lifecycleScope
import com.tambal_ban.workshop.ui.SuggestChangeActivity
import kotlinx.coroutines.launch
import android.content.res.ColorStateList
import android.os.Bundle
import android.view.View
import android.widget.Toast
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatDelegate
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import coil.load
import com.tambal_ban.BuildConfig
import com.tambal_ban.R
import com.tambal_ban.TambalBanApp
import com.tambal_ban.core.utils.AnalyticsHelper
import com.tambal_ban.core.utils.IntentUtils
import com.tambal_ban.core.ui.isNight
import com.tambal_ban.databinding.ActivityProfileBinding
import com.tambal_ban.databinding.ItemProfileChangeBinding
import com.tambal_ban.workshop.data.OwnChange
import androidx.core.view.ViewCompat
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
        applySafeArea(binding.root, bottom = false)
        setupBottomNav(R.id.nav_profile)

        setupObservers()
        setupListeners()

        setupRows()
        binding.tvAppVersion.text =
            getString(R.string.app_version, getString(R.string.app_name), BuildConfig.VERSION_NAME, BuildConfig.VERSION_CODE)

        // Pre-fill email from local storage immediately
        viewModel.userEmail?.let {
            binding.tvProfileEmail.text = it
            showInitial(it)
        }
    }

    override fun onResume() {
        super.onResume()
        // Refresh data whenever returning to this screen
        viewModel.getProfile()
        loadChanges()
    }

    private fun setupObservers() {
        viewModel.profile.observe(this) { profile ->
            if (profile != null) {
                val name = profile.fullName?.trim().orEmpty()
                val email = profile.email ?: viewModel.userEmail.orEmpty()
                binding.tvProfileName.text = name.ifEmpty { getString(R.string.title_profile) }
                binding.tvProfileEmail.text = email
                showInitial(name.ifEmpty { email })
                binding.ivAvatar.load(profile.avatarUrl?.takeIf { it.isNotEmpty() }) // the initial shows through until then
            }
        }

        viewModel.error.observe(this) { error ->
            if (error != null) {
                Toast.makeText(this, error, Toast.LENGTH_SHORT).show()
            }
        }

        viewModel.isLoggedOut.observe(this) { isLoggedOut ->
            if (isLoggedOut) {
                val intent = Intent(this, com.tambal_ban.map.ui.MainActivity::class.java)
                intent.flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
                startActivity(intent)
                finish()
            }
        }
    }

    private fun showInitial(from: String) {
        binding.tvInitial.text = from.take(1).uppercase()
    }

    /** The newest two; "Lihat semua" has the rest, and the reasons. */
    private fun loadChanges() {
        lifecycleScope.launch {
            showChanges(runCatching { (application as TambalBanApp).apiService.getMyChanges().body() }.getOrNull())
        }
    }

    private fun showChanges(changes: List<OwnChange>?) {
        binding.listChanges.removeAllViews()
        binding.btnMyChanges.visibility = if (changes.isNullOrEmpty()) View.GONE else View.VISIBLE
        binding.tvChangesNote.visibility = if (changes.isNullOrEmpty()) View.VISIBLE else View.GONE
        binding.tvChangesNote.setText(if (changes == null) R.string.my_changes_failed else R.string.my_changes_empty)
        changes?.take(2)?.forEach { change ->
            val row = ItemProfileChangeBinding.inflate(layoutInflater, binding.listChanges, true)
            row.tvName.text = change.name
            row.tvKind.setText(kindOf(change))
            row.tvStatus.setText(statusOf(change))
            val (text, fill) = when (change.status) {
                "applied", "partially_applied" -> R.color.success to R.color.success_container
                "rejected" -> R.color.on_surface_variant to R.color.surface_container_low
                else -> R.color.warning to R.color.warning_container
            }
            row.tvStatus.setTextColor(getColor(text))
            row.tvStatus.backgroundTintList = ColorStateList.valueOf(getColor(fill))
        }
        binding.btnMyChanges.setOnClickListener { showAllChanges(changes.orEmpty()) }
    }

    private fun kindOf(change: OwnChange) =
        (SuggestChangeActivity.Kind.values().firstOrNull { it.wire == change.kind } ?: SuggestChangeActivity.Kind.DATA).title

    private fun statusOf(change: OwnChange) = when (change.status) {
        "applied" -> R.string.change_applied
        "partially_applied" -> R.string.change_partial
        "rejected" -> R.string.change_rejected
        else -> R.string.change_pending
    }

    private fun showAllChanges(changes: List<OwnChange>) {
        val rows = changes.map { change ->
            val reason = change.decisionNote?.takeIf { change.status == "rejected" }?.let { "\n" + getString(R.string.change_reason, it) }.orEmpty()
            "${change.name}\n${getString(kindOf(change))} · ${getString(statusOf(change))}$reason"
        }
        MaterialAlertDialogBuilder(this)
            .setTitle(R.string.my_changes)
            .setItems(rows.toTypedArray(), null)
            .setPositiveButton(R.string.action_close, null)
            .show()
    }

    private fun setupRows() {
        binding.btnAddWorkshop.ivIcon.setImageResource(R.drawable.ic_add)
        binding.btnAddWorkshop.tvLabel.setText(R.string.action_add_workshop)
        binding.btnEditProfile.ivIcon.setImageResource(R.drawable.ic_person)
        binding.btnEditProfile.tvLabel.setText(R.string.action_edit_profile)
        binding.btnThemeToggle.ivIcon.setImageResource(R.drawable.ic_dark_mode)
        binding.btnThemeToggle.tvLabel.setText(R.string.setting_dark_mode)
        binding.btnRateUs.ivIcon.setImageResource(R.drawable.ic_star)
        binding.btnRateUs.tvLabel.setText(R.string.action_rate_app)
        binding.btnShareApp.ivIcon.setImageResource(R.drawable.ic_share)
        binding.btnShareApp.tvLabel.setText(R.string.action_share_app)
        binding.btnPrivacy.ivIcon.setImageResource(R.drawable.ic_shield)
        binding.btnPrivacy.tvLabel.setText(R.string.action_privacy)
        binding.btnDeleteAccount.ivIcon.setImageResource(R.drawable.ic_delete)
        binding.btnDeleteAccount.tvLabel.setText(R.string.action_delete_account)
        binding.btnLogout.ivIcon.setImageResource(R.drawable.ic_logout)
        binding.btnLogout.tvLabel.setText(R.string.dialog_logout_title)
        binding.btnLogout.ivChevron.visibility = View.GONE
        binding.btnThemeToggle.ivChevron.visibility = View.GONE
        binding.btnThemeToggle.rowSwitch.visibility = View.VISIBLE
        binding.btnThemeToggle.rowSwitch.isChecked = isNight()
        ViewCompat.setStateDescription(binding.btnThemeToggle.root, getString(if (isNight()) R.string.state_on else R.string.state_off))
    }

    private fun setupListeners() {
        binding.btnEditProfile.root.setOnClickListener {
            val intent = Intent(this, EditProfileActivity::class.java)
            startActivity(intent)
        }

        binding.btnAddWorkshop.root.setOnClickListener {
            val intent = Intent(this, AddWorkshopActivity::class.java)
            startActivity(intent)
        }

        binding.btnRateUs.root.setOnClickListener {
            openPlayStore()
        }

        binding.btnShareApp.root.setOnClickListener {
            AnalyticsHelper.logShare()
            shareApp()
        }

        binding.btnPrivacy.root.setOnClickListener { IntentUtils.openWeb(this, getString(R.string.url_privacy)) }
        binding.btnDeleteAccount.root.setOnClickListener { IntentUtils.openWeb(this, getString(R.string.url_delete_account)) }

        binding.btnLogout.root.setOnClickListener {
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

        binding.btnThemeToggle.root.setOnClickListener {
            val prefs = (application as TambalBanApp).authPrefs
            val dark = !isNight()
            val mode = if (dark) AppCompatDelegate.MODE_NIGHT_YES else AppCompatDelegate.MODE_NIGHT_NO
            prefs.setNightMode(mode)
            AnalyticsHelper.logEvent("theme_toggle", mapOf("dark_mode" to dark.toString()))
            AppCompatDelegate.setDefaultNightMode(mode) // starts this screen again in the new theme
        }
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
}
