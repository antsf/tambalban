package com.tambal_ban.auth.ui
import com.tambal_ban.auth.ui.*
import com.tambal_ban.auth.viewmodel.*
import com.tambal_ban.auth.data.*

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.util.Patterns
import android.view.View
import android.widget.Toast
import androidx.activity.addCallback
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import com.tambal_ban.R
import com.tambal_ban.core.utils.jpegBytes
import com.tambal_ban.databinding.ActivityEditProfileBinding
import kotlinx.coroutines.launch
import androidx.core.content.FileProvider
import com.google.android.material.bottomsheet.BottomSheetDialog
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import java.io.File
import com.tambal_ban.auth.viewmodel.ProfileViewModel

/**
 * US3 & US4: Edit Profile Activity.
 */
class EditProfileActivity : com.tambal_ban.core.ui.BaseActivity() {

    private lateinit var binding: ActivityEditProfileBinding
    private val viewModel: ProfileViewModel by viewModels()

    private val pickMedia = registerForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) {
            onImageSelected(uri)
        }
    }

    // What the server holds: anything else typed here is not saved yet.
    private var savedName = ""
    private var savedPhone = ""
    private var filled = false

    private var cameraImageUri: Uri? = null
    private val takePhoto = registerForActivityResult(ActivityResultContracts.TakePicture()) { success ->
        if (success) {
            cameraImageUri?.let { onImageSelected(it) }
        }
    }

    private val requestCameraPermission = registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) {
            launchCamera()
        } else {
            Toast.makeText(this, getString(R.string.error_camera_required), Toast.LENGTH_SHORT).show()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityEditProfileBinding.inflate(layoutInflater)
        setContentView(binding.root)
        applySafeArea(binding.root)

        filled = savedInstanceState?.getBoolean(KEY_FILLED) == true
        setupObservers()
        setupListeners()
        
        // Pre-fill email from Auth immediately
        viewModel.userEmail?.let {
            binding.etEmail.setText(it)
            binding.etEmail.isEnabled = false
        }

        viewModel.getProfile()
    }

    private fun setupObservers() {
        viewModel.profile.observe(this) { profile ->
            if (profile != null) {
                savedName = profile.fullName.orEmpty().trim()
                savedPhone = formatPhoneNumber(profile.phone).trim()
                // Fill once: a new photo reloads the profile, and must not undo what is being typed.
                if (!filled) {
                    filled = true
                    binding.etFullName.setText(profile.fullName.orEmpty())
                    binding.etEmail.setText(profile.email.orEmpty())
                    binding.etPhone.setText(formatPhoneNumber(profile.phone))
                }
                
                if (!profile.avatarUrl.isNullOrEmpty()) {
                    binding.avatarView.loadAvatar(profile.avatarUrl)
                }
            }
        }

        viewModel.isLoading.observe(this) { isLoading ->
            binding.btnSave.setLoading(isLoading)
        }

        viewModel.isUploading.observe(this) { isUploading ->
            binding.avatarView.setLoading(isUploading)
        }

        viewModel.isUpdateSuccess.observe(this) { success ->
            if (success) {
                Toast.makeText(this, getString(R.string.success_profile_updated), Toast.LENGTH_SHORT).show()
                finish()
            }
        }

        viewModel.error.observe(this) { error ->
            if (error != null) {
                Toast.makeText(this, error, Toast.LENGTH_SHORT).show()
            }
        }
    }

    private fun setupListeners() {
        binding.header.tvHeader.setText(R.string.action_edit_account)
        binding.header.btnBack.setOnClickListener { onBackPressedDispatcher.onBackPressed() }
        onBackPressedDispatcher.addCallback(this) { leave() }
        binding.btnChangePhoto.setOnClickListener { showImageSourceDialog() }

        binding.btnSave.setOnClickListener {
            validateAndSave()
        }

        binding.avatarView.setOnEditClickListener {
            showImageSourceDialog()
        }
    }

    private fun leave() {
        val unsaved = binding.etFullName.text.trim() != savedName || binding.etPhone.text.trim() != savedPhone
        if (!unsaved) return finish()
        MaterialAlertDialogBuilder(this)
            .setTitle(R.string.dialog_discard_title)
            .setMessage(R.string.dialog_discard_message)
            .setPositiveButton(R.string.dialog_confirm) { _, _ -> finish() }
            .setNegativeButton(R.string.dialog_cancel, null)
            .show()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putBoolean(KEY_FILLED, filled)
    }

    private fun showImageSourceDialog() {
        val dialog = BottomSheetDialog(this)
        val view = layoutInflater.inflate(R.layout.dialog_choose_image_source, null)
        
        view.findViewById<View>(R.id.btnCamera).setOnClickListener {
            checkCameraPermissionAndLaunch()
            dialog.dismiss()
        }
        
        view.findViewById<View>(R.id.btnGallery).setOnClickListener {
            pickMedia.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
            dialog.dismiss()
        }
        
        dialog.setContentView(view)
        dialog.show()
    }

    private fun checkCameraPermissionAndLaunch() {
        if (androidx.core.content.ContextCompat.checkSelfPermission(this, android.Manifest.permission.CAMERA) 
            == android.content.pm.PackageManager.PERMISSION_GRANTED) {
            launchCamera()
        } else {
            requestCameraPermission.launch(android.Manifest.permission.CAMERA)
        }
    }

    private fun launchCamera() {
        val photoFile = File(getExternalFilesDir(android.os.Environment.DIRECTORY_PICTURES), "avatar_${System.currentTimeMillis()}.jpg")
        cameraImageUri = FileProvider.getUriForFile(this, "${packageName}.fileprovider", photoFile)
        takePhoto.launch(cameraImageUri)
    }

    private fun validateAndSave() {
        val name = binding.etFullName.text.trim()
        val email = binding.etEmail.text.trim()
        val phone = binding.etPhone.text.trim()

        if (name.isEmpty()) {
            binding.etFullName.setError(getString(R.string.error_name_required))
            return
        }

        if (email.isEmpty() || !Patterns.EMAIL_ADDRESS.matcher(email).matches()) {
            binding.etEmail.setError(getString(R.string.error_email_invalid))
            return
        }

        viewModel.updateProfile(name, phone)
    }

    private fun onImageSelected(uri: Uri) {
        lifecycleScope.launch {
            val bytes = jpegBytes(this@EditProfileActivity, uri)
            if (bytes != null) viewModel.uploadAvatar(bytes, "image/jpeg")
            else Toast.makeText(this@EditProfileActivity, R.string.error_photo_unreadable, Toast.LENGTH_LONG).show()
        }
    }

    private fun formatPhoneNumber(phone: String?): String {
        if (phone == null) return ""
        return when {
            phone.startsWith("+62") -> "0" + phone.substring(3)
            phone.startsWith("62") -> "0" + phone.substring(2)
            else -> phone
        }
    }

    private companion object {
        const val KEY_FILLED = "filled"
    }
}
