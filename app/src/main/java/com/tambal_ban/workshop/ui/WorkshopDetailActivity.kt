package com.tambal_ban.workshop.ui

import android.annotation.SuppressLint
import android.content.Intent
import android.content.DialogInterface
import android.os.Bundle
import android.view.View
import android.widget.Toast
import androidx.activity.viewModels
import androidx.appcompat.app.AlertDialog
import androidx.core.text.HtmlCompat
import coil.load
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.tambal_ban.R
import com.tambal_ban.TambalBanApp
import com.tambal_ban.auth.ui.LoginActivity
import com.tambal_ban.core.location.LocationService
import com.tambal_ban.core.ui.BaseActivity
import com.tambal_ban.core.ui.isNight
import com.tambal_ban.core.ui.show
import com.tambal_ban.core.utils.AnalyticsHelper
import com.tambal_ban.core.utils.Constants
import com.tambal_ban.core.utils.GeoUtils
import com.tambal_ban.core.utils.IntentUtils
import com.tambal_ban.core.utils.MapUtils
import com.tambal_ban.databinding.ActivityWorkshopDetailBinding
import com.tambal_ban.databinding.DialogReviewBinding
import com.tambal_ban.databinding.ItemDetailRowBinding
import com.tambal_ban.workshop.data.Workshop
import com.tambal_ban.workshop.viewmodel.WorkshopDetailViewModel
import org.osmdroid.tileprovider.tilesource.TileSourceFactory
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.CustomZoomButtonsController
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.Marker

class WorkshopDetailActivity : BaseActivity() {

    private lateinit var binding: ActivityWorkshopDetailBinding
    private val viewModel: WorkshopDetailViewModel by viewModels()
    private var workshopId: String? = null
    private val reviewAdapter = ReviewAdapter()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityWorkshopDetailBinding.inflate(layoutInflater)
        setContentView(binding.root)
        applySafeArea(binding.root)

        workshopId = intent.getStringExtra(Constants.EXTRA_WORKSHOP_ID)
        binding.rvReviews.adapter = reviewAdapter

        setupListeners()
        setupObservers()
        load()
    }

    private fun load() {
        binding.viewErrorState.root.visibility = View.GONE
        binding.progress.visibility = View.VISIBLE
        workshopId?.let { viewModel.loadWorkshop(it) }
    }

    private fun setupListeners() {
        binding.btnBack.setOnClickListener { finish() }
        binding.viewErrorState.btnRetry.setOnClickListener { load() }
        binding.btnCall.setOnClickListener {
            val phone = viewModel.workshop.value?.phone ?: return@setOnClickListener
            AnalyticsHelper.logEvent("call_workshop")
            if (!IntentUtils.dialPhoneNumber(this, phone)) {
                Toast.makeText(this, getString(R.string.error_phone_unavailable), Toast.LENGTH_SHORT).show()
            }
        }
        binding.btnRoute.setOnClickListener { openRoute() }
        binding.btnNavigate.setOnClickListener { openRoute() }
        binding.btnAddPhoto.setOnClickListener { suggest(SuggestChangeActivity.Kind.DATA) }
        binding.btnComplete.setOnClickListener { suggest(SuggestChangeActivity.Kind.DATA) }
        binding.btnSuggest.setOnClickListener { chooseSuggestion() }
        binding.btnWriteReview.setOnClickListener { if (loggedInOr(R.string.review_login)) writeReview() }
    }

    private fun openRoute() {
        val workshop = viewModel.workshop.value ?: return
        AnalyticsHelper.logEvent("navigate_to_workshop")
        IntentUtils.openNavigation(this, workshop.lat, workshop.lon, workshop.name)
    }

    /** Sends a guest to the login screen, with [message] as the reason. */
    private fun loggedInOr(message: Int): Boolean {
        if ((application as TambalBanApp).authRepository.isLoggedIn()) return true
        Toast.makeText(this, getString(message), Toast.LENGTH_SHORT).show()
        startActivity(Intent(this, LoginActivity::class.java))
        return false
    }

    private fun suggest(kind: SuggestChangeActivity.Kind) {
        val id = workshopId ?: return
        if (loggedInOr(R.string.suggest_login)) startActivity(SuggestChangeActivity.intent(this, id, kind))
    }

    private fun chooseSuggestion() {
        if (!loggedInOr(R.string.suggest_login)) return
        val kinds = SuggestChangeActivity.Kind.values()
        MaterialAlertDialogBuilder(this)
            .setTitle(R.string.suggest_title)
            .setItems(kinds.map { getString(it.title) }.toTypedArray()) { _, which -> suggest(kinds[which]) }
            .show()
    }

    private fun writeReview() {
        val id = workshopId ?: return
        val form = DialogReviewBinding.inflate(layoutInflater)
        val dialog: AlertDialog = MaterialAlertDialogBuilder(this)
            .setTitle(R.string.action_write_review)
            .setView(form.root)
            .setPositiveButton(R.string.btn_submit) { _, _ ->
                viewModel.submitReview(id, form.ratingBar.rating.toInt(), form.etComment.text.toString().trim())
            }
            .setNegativeButton(R.string.dialog_cancel, null)
            .show()
        val send = dialog.getButton(DialogInterface.BUTTON_POSITIVE)
        send.isEnabled = false
        form.ratingBar.setOnRatingBarChangeListener { _, rating, _ -> send.isEnabled = rating >= 1 }
    }

    private fun setupObservers() {
        viewModel.workshop.observe(this) { workshop ->
            binding.progress.visibility = View.GONE
            binding.content.visibility = if (workshop == null) View.INVISIBLE else View.VISIBLE
            binding.viewErrorState.root.visibility = if (workshop == null) View.VISIBLE else View.GONE
            workshop?.let(::showWorkshop)
        }

        viewModel.reviews.observe(this) { reviews ->
            reviewAdapter.submitList(reviews)
            binding.rvReviews.visibility = if (reviews.isEmpty()) View.GONE else View.VISIBLE
            binding.tvReviewSummary.text =
                if (reviews.isEmpty()) getString(R.string.reviews_empty)
                else getString(R.string.reviews_average, reviews.map { it.rating }.average(), reviews.size)
        }

        viewModel.error.observe(this) { error ->
            error?.let { Toast.makeText(this, it, Toast.LENGTH_SHORT).show() }
        }

        viewModel.reviewSubmissionResult.observe(this) { result ->
            val message = if (result.isSuccess) R.string.success_review_sent else R.string.error_review_failed
            Toast.makeText(this, getString(message), Toast.LENGTH_SHORT).show()
        }
    }

    private fun showWorkshop(workshop: Workshop) {
        val from = LocationService.getInstance(this).location.value
        val distance = from?.let { GeoUtils.calculateDistance(it.latitude, it.longitude, workshop.lat, workshop.lon) }
        val address = workshop.address?.takeIf { it.isNotBlank() }
        val phone = workshop.phone?.takeIf { it.isNotBlank() }
        val hours = workshop.openingHours?.takeIf { it.isNotBlank() }
        val area = listOfNotNull(workshop.city, workshop.province).filter { it.isNotBlank() }.distinct().joinToString(", ")

        binding.tvWorkshopName.text = workshop.name
        binding.distancePlate.show(distance)
        binding.tvStraightLine.visibility = if (distance == null) View.GONE else View.VISIBLE
        binding.tvSource.setText(if (workshop.source == "osm") R.string.source_osm else R.string.source_user)

        if (address != null) {
            showRow(binding.rowAddress, R.string.suggest_address, listOf(address, area).filter { it.isNotEmpty() }.joinToString(", "))
        } else {
            showRow(binding.rowAddress, R.string.label_city, area)
        }
        showRow(binding.rowPhone, R.string.suggest_phone, phone.orEmpty())
        showRow(binding.rowHours, R.string.label_hours, hours.orEmpty())

        val missing = listOfNotNull(
            getString(R.string.missing_address).takeIf { address == null },
            getString(R.string.missing_phone).takeIf { phone == null },
            getString(R.string.missing_hours).takeIf { hours == null }
        )
        binding.groupMissing.visibility = if (missing.isEmpty()) View.GONE else View.VISIBLE
        binding.tvMissing.text =
            HtmlCompat.fromHtml(getString(R.string.detail_missing, joinNames(missing)), HtmlCompat.FROM_HTML_MODE_COMPACT)

        binding.btnCall.visibility = if (phone == null) View.GONE else View.VISIBLE
        binding.btnRoute.visibility = if (phone == null) View.GONE else View.VISIBLE
        binding.btnNavigate.visibility = if (phone == null) View.VISIBLE else View.GONE

        val photo = workshop.imageUrl?.takeIf { it.isNotBlank() }
        if (photo == null) showHeaderMap(workshop) else {
            binding.groupHeaderMap.visibility = View.GONE
            binding.ivWorkshopImage.visibility = View.VISIBLE
            binding.ivWorkshopImage.contentDescription = getString(R.string.workshop_photo, workshop.name)
            binding.ivWorkshopImage.load(photo) {
                crossfade(true)
                placeholder(R.drawable.bg_placeholder_workshop)
                listener(onError = { _, _ -> showHeaderMap(workshop) })
            }
            binding.groupSmallMap.visibility = View.VISIBLE
            showMap(binding.smallMap, workshop)
        }
    }

    private fun showRow(row: ItemDetailRowBinding, label: Int, value: String) {
        row.root.visibility = if (value.isEmpty()) View.GONE else View.VISIBLE
        row.tvLabel.setText(label)
        row.tvValue.text = value
    }

    private fun showHeaderMap(workshop: Workshop) {
        binding.ivWorkshopImage.visibility = View.GONE
        binding.groupSmallMap.visibility = View.GONE
        binding.groupHeaderMap.visibility = View.VISIBLE
        showMap(binding.headerMap, workshop)
    }

    /** A still picture of the place: touches go to the page, so it keeps scrolling. */
    @SuppressLint("ClickableViewAccessibility")
    private fun showMap(map: MapView, workshop: Workshop) {
        val place = GeoPoint(workshop.lat, workshop.lon)
        map.contentDescription = getString(R.string.workshop_map, workshop.name)
        map.setOnTouchListener { _, _ -> true }
        map.setTileSource(TileSourceFactory.MAPNIK)
        map.isTilesScaledToDpi = true
        map.zoomController.setVisibility(CustomZoomButtonsController.Visibility.NEVER)
        map.overlayManager.tilesOverlay.setColorFilter(MapUtils.getColorFilter(isNight()))
        map.controller.setZoom(Constants.DEFAULT_ZOOM)
        map.controller.setCenter(place)
        map.overlays.clear()
        LocationService.getInstance(this).location.value?.let {
            addIcon(map, GeoPoint(it.latitude, it.longitude), MapUtils.locationDot(this))
        }
        addIcon(map, place, MapUtils.selectedMarker(this))
        map.invalidate()
    }

    private fun addIcon(map: MapView, at: GeoPoint, image: android.graphics.drawable.Drawable) {
        map.overlays.add(Marker(map).apply {
            position = at
            icon = image
            setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_CENTER)
        })
    }
}

/** "alamat", "alamat dan telepon", "alamat, telepon, dan jam buka" */
internal fun joinNames(names: List<String>): String = when (names.size) {
    0, 1 -> names.joinToString()
    2 -> names.joinToString(" dan ")
    else -> names.dropLast(1).joinToString(", ") + ", dan " + names.last()
}
