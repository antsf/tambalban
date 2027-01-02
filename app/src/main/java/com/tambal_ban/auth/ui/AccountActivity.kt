package com.tambal_ban.auth.ui

import android.content.Intent
import android.content.res.ColorStateList
import android.os.Bundle
import android.view.View
import android.widget.Toast
import androidx.activity.viewModels
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.tambal_ban.R
import com.tambal_ban.auth.viewmodel.ProfileViewModel
import com.tambal_ban.core.ui.BaseActivity
import com.tambal_ban.core.utils.AnalyticsHelper
import com.tambal_ban.core.utils.IntentUtils
import com.tambal_ban.databinding.ActivityAccountBinding
import com.tambal_ban.map.ui.MainActivity

/** Kelola akun: who is signed in, and what can be done with the account. */
class AccountActivity : BaseActivity() {

    private lateinit var binding: ActivityAccountBinding
    private val viewModel: ProfileViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityAccountBinding.inflate(layoutInflater)
        setContentView(binding.root)
        applySafeArea(binding.root)
        setupRows()

        viewModel.userEmail?.let { show(null, it, null) }
        viewModel.profile.observe(this) { profile ->
            if (profile != null) show(profile.fullName, profile.email ?: viewModel.userEmail.orEmpty(), profile.avatarUrl)
        }
        viewModel.error.observe(this) { error ->
            if (error != null) Toast.makeText(this, error, Toast.LENGTH_SHORT).show()
        }
        viewModel.isLoggedOut.observe(this) { isLoggedOut ->
            if (isLoggedOut) {
                startActivity(Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK))
                finish()
            }
        }
    }

    override fun onResume() {
        super.onResume()
        viewModel.getProfile() // Edit akun may have changed it
    }

    private fun show(name: String?, email: String, photo: String?) =
        showPerson(name, email, photo, binding.tvName, binding.tvEmail, binding.avatarView)

    private fun setupRows() {
        binding.header.tvHeader.setText(R.string.title_account)
        binding.header.btnBack.setOnClickListener { finish() }
        binding.header.btnAction.visibility = View.VISIBLE
        binding.header.btnAction.setOnClickListener { confirmLogout() }

        binding.btnEditAccount.apply {
            rowDivider.visibility = View.GONE
            ivIcon.setImageResource(R.drawable.ic_edit)
            tvLabel.setText(R.string.action_edit_account)
            tvRowNote.setText(R.string.edit_account_note)
            tvRowNote.visibility = View.VISIBLE
            root.setOnClickListener { startActivity(Intent(this@AccountActivity, EditProfileActivity::class.java)) }
        }
        binding.btnDeleteAccount.apply {
            ivIcon.setImageResource(R.drawable.ic_delete)
            ivIcon.imageTintList = ColorStateList.valueOf(getColor(R.color.error))
            tvLabel.setText(R.string.action_delete_account)
            tvLabel.setTextColor(getColor(R.color.error))
            tvRowNote.setText(R.string.delete_account_note)
            tvRowNote.visibility = View.VISIBLE
            root.setOnClickListener { IntentUtils.openWeb(this@AccountActivity, getString(R.string.url_delete_account)) }
        }
    }

    private fun confirmLogout() {
        MaterialAlertDialogBuilder(this)
            .setTitle(R.string.dialog_logout_title)
            .setMessage(R.string.dialog_logout_message)
            .setPositiveButton(R.string.dialog_confirm) { _, _ ->
                AnalyticsHelper.logEvent("logout")
                viewModel.logout()
            }
            .setNegativeButton(R.string.dialog_cancel, null)
            .show()
    }
}
