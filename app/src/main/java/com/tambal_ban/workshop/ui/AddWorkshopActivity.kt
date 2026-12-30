package com.tambal_ban.workshop.ui

import android.Manifest
import android.annotation.SuppressLint
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import android.os.Environment
import android.text.TextUtils
import android.view.View
import android.widget.Toast
import androidx.activity.OnBackPressedCallback
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.core.text.HtmlCompat
import androidx.lifecycle.lifecycleScope
import coil.load
import com.google.android.material.bottomsheet.BottomSheetDialog
import com.tambal_ban.R
import com.tambal_ban.TambalBanApp
import com.tambal_ban.auth.ui.LoginActivity
import com.tambal_ban.core.location.LocationService
import com.tambal_ban.core.network.userMessage
import com.tambal_ban.core.ui.BaseActivity
import com.tambal_ban.core.ui.isNight
import com.tambal_ban.core.utils.AnalyticsHelper
import com.tambal_ban.core.utils.Constants
import com.tambal_ban.core.utils.MapUtils
import com.tambal_ban.databinding.ActivityAddWorkshopBinding
import com.tambal_ban.workshop.data.Workshop
import com.tambal_ban.workshop.data.WorkshopSubmission
import com.tambal_ban.workshop.viewmodel.AddWorkshopViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import org.osmdroid.events.MapListener
import org.osmdroid.events.ScrollEvent
import org.osmdroid.events.ZoomEvent
import org.osmdroid.tileprovider.tilesource.TileSourceFactory
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.CustomZoomButtonsController
import org.osmdroid.views.overlay.Marker
import java.io.File

class AddWorkshopActivity : BaseActivity() {

    private lateinit var binding: ActivityAddWorkshopBinding
    private val viewModel: AddWorkshopViewModel by viewModels()
    private val locationService by lazy { LocationService.getInstance(this) }
    private var locating: Job? = null

    private val pickMedia = registerForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) showPhoto(uri)
    }
    private val takePhoto = registerForActivityResult(ActivityResultContracts.TakePicture()) { taken ->
        if (taken) viewModel.cameraPhoto?.let(::showPhoto)
    }
    private val askCamera = registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) launchCamera() else toast(getString(R.string.error_camera_required))
    }
    private val askLocation = registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { granted ->
        if (granted.containsValue(true)) locate() else toast(getString(R.string.add_location_denied))
    }
    private val backToPin = object : OnBackPressedCallback(false) {
        override fun handleOnBackPressed() = viewModel.backToPin()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityAddWorkshopBinding.inflate(layoutInflater)
        setContentView(binding.root)
        applySafeArea(binding.root)
        onBackPressedDispatcher.addCallback(this, backToPin)

        setupMap()
        setupListeners()
        setupObservers()
        viewModel.photo?.let(::showPhoto)
    }

    override fun onResume() {
        super.onResume()
        binding.map.onResume()
    }

    override fun onPause() {
        binding.map.onPause()
        super.onPause()
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun setupMap() = with(binding.map) {
        setTileSource(TileSourceFactory.MAPNIK)
        isTilesScaledToDpi = true
        setMultiTouchControls(true)
        zoomController.setVisibility(CustomZoomButtonsController.Visibility.NEVER)
        overlayManager.tilesOverlay.setColorFilter(MapUtils.getColorFilter(isNight()))
        val start = viewModel.pin?.let { GeoPoint(it[0], it[1]) } ?: locationService.location.value?.let { GeoPoint(it.latitude, it.longitude) }
        controller.setZoom(if (start == null) 11.0 else PIN_ZOOM)
        controller.setCenter(start ?: GeoPoint(Constants.DEFAULT_LATITUDE, Constants.DEFAULT_LONGITUDE))
        addMapListener(object : MapListener {
            override fun onScroll(event: ScrollEvent?): Boolean { mapMoved(); return false }
            override fun onZoom(event: ZoomEvent?): Boolean { mapMoved(); return false }
        })
        setOnTouchListener { _, _ -> locating?.cancel(); false } // whoever moves the map now means that place
        post { mapMoved() }
        if (start == null && locationService.hasLocationPermission()) locate()
    }

    private fun mapMoved() {
        if (viewModel.onForm.value == true) return
        val centre = binding.map.mapCenter
        val near = binding.map.zoomLevelDouble >= MIN_PIN_ZOOM
        val inIndonesia = centre.latitude in -11.0..6.0 && centre.longitude in 95.0..141.0
        binding.tvPinHint.setText(
            when {
                !near -> R.string.add_zoom_in
                !inIndonesia -> R.string.add_outside
                else -> R.string.suggest_pin_hint
            }
        )
        viewModel.movePin(if (near && inIndonesia) doubleArrayOf(centre.latitude, centre.longitude) else null)
    }

    private fun locate() {
        locating?.cancel()
        locating = lifecycleScope.launch {
            val here = locationService.currentLocation() ?: return@launch toast(getString(R.string.add_location_missing))
            binding.map.controller.setZoom(PIN_ZOOM)
            binding.map.controller.setCenter(GeoPoint(here.latitude, here.longitude))
        }
    }

    private fun setupListeners() {
        binding.header.btnBack.setOnClickListener { onBackPressedDispatcher.onBackPressed() }
        binding.btnChangePin.setOnClickListener { viewModel.backToPin() }
        binding.btnMyLocation.setOnClickListener {
            if (locationService.hasLocationPermission()) locate()
            else askLocation.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION))
        }
        binding.btnNext.setOnClickListener {
            if (viewModel.pin == null) toast(binding.tvPinHint.text.toString()) else viewModel.next()
        }
        binding.btnSame.setOnClickListener {
            val same = viewModel.twin.value ?: return@setOnClickListener
            startActivity(Intent(this, WorkshopDetailActivity::class.java).putExtra(Constants.EXTRA_WORKSHOP_ID, same.id))
            finish()
        }
        binding.btnPhoto.setOnClickListener { choosePhoto() }
        binding.btnSubmit.setOnClickListener { submit() }
    }

    private fun setupObservers() {
        viewModel.onForm.observe(this) { onForm ->
            backToPin.isEnabled = onForm
            binding.header.tvHeader.setText(if (onForm) R.string.add_details else R.string.action_add_workshop)
            binding.header.tvStep.text = getString(R.string.add_step, if (onForm) 2 else 1)
            binding.stepPin.visibility = if (onForm) View.GONE else View.VISIBLE
            binding.pinActions.visibility = binding.stepPin.visibility
            binding.stepForm.visibility = if (onForm) View.VISIBLE else View.GONE
            binding.formActions.visibility = binding.stepForm.visibility
        }
        viewModel.twin.observe(this, ::showTwin)
        viewModel.area.observe(this) { area ->
            val pin = viewModel.pin ?: return@observe
            binding.tvPin.text = area?.label?.takeIf { it.isNotEmpty() }?.let { getString(R.string.add_pin_near, it) }
                ?: getString(R.string.add_pin_at, pin[0], pin[1])
        }
        viewModel.isLoading.observe(this) { loading ->
            binding.btnNext.setLoading(loading)
            binding.btnSubmit.setLoading(loading)
        }
        viewModel.result.observe(this) { result ->
            result.onSuccess {
                AnalyticsHelper.logEvent("workshop_submit")
                toast(getString(R.string.add_sent))
                finish()
            }.onFailure { error ->
                // The session can end while the form is open; the form stays to be sent again.
                if (!isLoggedIn()) signIn() else toast(error.userMessage(this, R.string.suggest_failed))
            }
        }
    }

    private fun showTwin(twin: Workshop?) {
        binding.tvTwin.visibility = if (twin == null) View.GONE else View.VISIBLE
        binding.btnSame.visibility = binding.tvTwin.visibility
        binding.btnNext.setText(getString(if (twin == null) R.string.add_next else R.string.add_not_same))
        binding.map.overlays.removeAll { it is Marker }
        if (twin != null) {
            val text = getString(R.string.add_twin, TextUtils.htmlEncode(twin.name), (twin.distance!! * 1000).toInt())
            binding.tvTwin.text = HtmlCompat.fromHtml(text, HtmlCompat.FROM_HTML_MODE_COMPACT)
            binding.map.overlays.add(Marker(binding.map).apply {
                position = GeoPoint(twin.lat, twin.lon)
                title = twin.name
                icon = MapUtils.circleIcon(
                    this@AddWorkshopActivity, 28, 8, getColor(R.color.signal), getColor(R.color.ink), 2, getColor(R.color.marker_ring)
                )
                setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_CENTER)
                setOnMarkerClickListener { _, _ -> true }
            })
        }
        binding.map.invalidate()
    }

    private fun submit() = with(binding) {
        val pin = viewModel.pin ?: return@with viewModel.backToPin()
        val name = etName.text.trim()
        val phone = etPhone.text.trim()
        etName.setError(if (name.length < 2) getString(R.string.add_name_required) else null)
        etPhone.setError(if (phone.isEmpty() || isPhone(phone)) null else getString(R.string.add_phone_invalid))
        if (name.length < 2) { etName.requestFocus(); return@with }
        if (phone.isNotEmpty() && !isPhone(phone)) { etPhone.requestFocus(); return@with }
        if (!isLoggedIn()) return@with signIn()
        viewModel.submit(
            WorkshopSubmission(
                name = name,
                lat = pin[0],
                lon = pin[1],
                address = etAddress.text.trim().ifEmpty { null },
                phone = phone.ifEmpty { null },
                whatsapp = phone.takeIf { it.isNotEmpty() && cbWhatsapp.isChecked },
                openingHours = etHours.text.trim().ifEmpty { null },
                motorcycleTyres = cbMotorcycle.isChecked,
                carTyres = cbCar.isChecked,
                truckTyres = cbTruck.isChecked,
                tubelessRepair = cbTubeless.isChecked,
                vulcanizer = cbVulcanizer.isChecked,
                balancing = cbBalancing.isChecked,
                spooring = cbSpooring.isChecked,
                roadsideService = cbRoadside.isChecked,
            )
        )
    }

    private fun isLoggedIn() = (application as TambalBanApp).authRepository.isLoggedIn()

    private fun signIn() {
        toast(getString(R.string.add_login))
        startActivity(Intent(this, LoginActivity::class.java))
    }

    private fun showPhoto(uri: Uri) {
        viewModel.photo = uri
        binding.ivPhoto.load(uri)
        binding.ivPhoto.visibility = View.VISIBLE
        binding.ivCamera.visibility = View.GONE
        binding.tvPhoto.setText(R.string.add_photo_change)
    }

    private fun choosePhoto() {
        val dialog = BottomSheetDialog(this)
        dialog.setContentView(R.layout.dialog_choose_image_source)
        dialog.findViewById<View>(R.id.btnCamera)?.setOnClickListener {
            dialog.dismiss()
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) launchCamera()
            else askCamera.launch(Manifest.permission.CAMERA)
        }
        dialog.findViewById<View>(R.id.btnGallery)?.setOnClickListener {
            dialog.dismiss()
            pickMedia.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
        }
        dialog.show()
    }

    private fun launchCamera() {
        val file = File(getExternalFilesDir(Environment.DIRECTORY_PICTURES), "workshop_${System.currentTimeMillis()}.jpg")
        val uri = FileProvider.getUriForFile(this, "$packageName.fileprovider", file)
        viewModel.cameraPhoto = uri
        takePhoto.launch(uri)
    }

    private fun toast(message: String) = Toast.makeText(this, message, Toast.LENGTH_LONG).show()

    private companion object {
        const val PIN_ZOOM = 18.0
        const val MIN_PIN_ZOOM = 15.0 // from here a pin can sit on one building
    }
}

internal fun isPhone(text: String): Boolean = text.matches(Regex("[0-9+\\-()\\s]+")) && text.count { it.isDigit() } >= 6
