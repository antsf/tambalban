package com.tambal_ban.map.ui
import com.tambal_ban.map.ui.* 
import com.tambal_ban.map.viewmodel.* 

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Rect
import android.os.Bundle
import android.view.MotionEvent
import android.view.View
import android.view.inputmethod.InputMethodManager
import android.widget.EditText
import android.widget.Toast
import androidx.activity.OnBackPressedCallback
import androidx.lifecycle.lifecycleScope
import coil.load
import com.google.android.material.bottomsheet.BottomSheetBehavior
import com.tambal_ban.auth.ui.LoginActivity
import com.tambal_ban.auth.ui.ProfileActivity
import com.tambal_ban.core.ui.show
import com.tambal_ban.core.utils.AnalyticsHelper
import kotlinx.coroutines.launch
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.core.content.ContextCompat
import com.tambal_ban.R
import com.tambal_ban.workshop.data.Workshop
import com.tambal_ban.databinding.ActivityMainBinding
import com.tambal_ban.core.ui.dp
import com.tambal_ban.core.ui.isNight
import com.tambal_ban.core.ui.setup
import com.tambal_ban.core.utils.Constants
import com.tambal_ban.core.utils.IntentUtils
import com.tambal_ban.core.utils.MapUtils
import com.tambal_ban.workshop.ui.WorkshopDetailActivity
import org.osmdroid.events.DelayedMapListener
import org.osmdroid.events.MapListener
import org.osmdroid.events.ScrollEvent
import org.osmdroid.events.ZoomEvent
import org.osmdroid.tileprovider.tilesource.TileSourceFactory
import org.osmdroid.util.GeoPoint
import org.osmdroid.util.TileSystem
import org.osmdroid.views.CustomZoomButtonsController
import org.osmdroid.views.overlay.Marker
import org.osmdroid.views.overlay.mylocation.GpsMyLocationProvider
import org.osmdroid.views.overlay.mylocation.MyLocationNewOverlay

/**
 * T009: MainActivity with unified state management (Loading, Empty, Error, Content).
 */
class MainActivity : com.tambal_ban.core.ui.BaseActivity() {

    private lateinit var binding: ActivityMainBinding
    private val viewModel: MainViewModel by viewModels()
    private var myLocationOverlay: MyLocationNewOverlay? = null
    private lateinit var workshopAdapter: NearbyWorkshopAdapter
    private lateinit var suggestionAdapter: SearchSuggestionAdapter
    private var hasCenteredOnUser = false
    private var selected: Workshop? = null
    private val sheet by lazy { BottomSheetBehavior.from(binding.bottomSheet) }

    private val backInSheet = object : OnBackPressedCallback(false) {
        override fun handleOnBackPressed() {
            if (selected != null) showDetail(null) else sheet.state = BottomSheetBehavior.STATE_HALF_EXPANDED
        }
    }

    private val locationPermissionRequest =
        registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { permissions ->
            if (permissions[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
                permissions[Manifest.permission.ACCESS_COARSE_LOCATION] == true
            ) {
                enableMyLocation()
            } else {
                Toast.makeText(this, getString(R.string.error_location_needed), Toast.LENGTH_SHORT).show()
            }
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Initialize osmdroid
        org.osmdroid.config.Configuration.getInstance().load(
            this,
            androidx.preference.PreferenceManager.getDefaultSharedPreferences(this)
        )

        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)
        applySafeArea(binding.root, bottom = false)
        setupBottomNav(R.id.nav_map)

        setupMap()
        setupBottomSheet()
        setupSearch()
        setupFilters()
        setupAccountButton()
        setupObservers()
        checkLocationPermission()
        
        // Setup Retry Button
        binding.viewErrorState.btnRetry.setOnClickListener {
            val query = binding.searchOverlay.etSearch.text.toString()
            if (query.isNotEmpty()) {
                viewModel.searchWorkshops(query)
            } else {
                viewModel.userLocation.value?.let {
                    viewModel.fetchNearbyWorkshops(it.latitude, it.longitude)
                }
            }
        }

        // Load banner ad
        val adMobManager = (application as com.tambal_ban.TambalBanApp).adMobManager
        adMobManager.loadBannerAd(this, binding.adContainer)
    }

    private fun setupSearch() {
        binding.searchOverlay.setup(
            this,
            onTextChanged = { query ->
                viewModel.onSearchTextChanged(query)
                if (query.isEmpty()) binding.searchOverlay.suggestionsCard.visibility = View.GONE
            },
            onSearch = { query ->
                binding.searchOverlay.suggestionsCard.visibility = View.GONE
                viewModel.searchWorkshops(query)
            }
        )

        suggestionAdapter = SearchSuggestionAdapter { workshop ->
            binding.searchOverlay.etSearch.setText(workshop.name)
            binding.searchOverlay.etSearch.clearFocus()
            binding.searchOverlay.suggestionsCard.visibility = View.GONE
            val imm = getSystemService(INPUT_METHOD_SERVICE) as InputMethodManager
            imm.hideSoftInputFromWindow(binding.searchOverlay.etSearch.windowToken, 0)
            
            viewModel.showWorkshop(workshop)
            showDetail(workshop)
        }

        binding.searchOverlay.rvSuggestions.adapter = suggestionAdapter
    }

    /** Three stops like Google Maps: the title only, half the screen, and up to the search field. It never hides. */
    private fun setupBottomSheet() {
        sheet.halfExpandedRatio = 0.5f
        sheet.state = BottomSheetBehavior.STATE_HALF_EXPANDED
        sheet.addBottomSheetCallback(object : BottomSheetBehavior.BottomSheetCallback() {
            override fun onStateChanged(bottomSheet: View, newState: Int) = onSheetMoved()
            override fun onSlide(bottomSheet: View, slideOffset: Float) = onSheetMoved()
        })
        // Measured, because the header and the floating bar grow with the font size
        binding.bottomSheet.parent.let { it as View }.addOnLayoutChangeListener { parent, _, _, _, _, _, _, _, _ ->
            parent.post { fitSheet(parent) }
        }
        binding.sheetHeader.addOnLayoutChangeListener { header, _, _, _, _, _, _, _, _ ->
            header.post { if (sheet.peekHeight != header.height) sheet.peekHeight = header.height }
        }
        // Its height changes when the suggestions open or close
        binding.searchOverlay.root.addOnLayoutChangeListener { view, _, _, _, _, _, _, _, _ -> view.post { onSheetMoved() } }
        onBackPressedDispatcher.addCallback(this, backInSheet)
        binding.btnCloseDetail.setOnClickListener { showDetail(null) }

        workshopAdapter = NearbyWorkshopAdapter(onSelect = ::selectWorkshop, onRoute = ::route)
        binding.rvWorkshopsNearby.apply {
            layoutManager = androidx.recyclerview.widget.LinearLayoutManager(this@MainActivity)
            adapter = workshopAdapter
        }
    }

    /** Fully open, the sheet stops below the search field and covers the filters. */
    private fun fitSheet(parent: View) {
        val top = binding.searchOverlay.searchCard.height + dp(20)
        val height = parent.height - top
        if (height <= 0 || binding.bottomSheet.layoutParams.height == height) return
        sheet.expandedOffset = top
        binding.bottomSheet.layoutParams = binding.bottomSheet.layoutParams.apply { this.height = height }
        binding.mapView.setMapCenterOffset(0, -parent.height / 6) // between the filters and the half sheet
    }

    private fun onSheetMoved() {
        val parent = binding.bottomSheet.parent as View
        // Nearly fully open, the button and the credit would sit on the search field
        val visibility = if (binding.bottomSheet.top < parent.height * 0.4f) View.INVISIBLE else View.VISIBLE
        binding.fabMyLocation.visibility = visibility
        binding.tvAttribution.visibility = visibility
        // The chips give way to the search suggestions, and to the sheet once it reaches them
        val chipsBottom = binding.searchOverlay.searchCard.height + dp(20) + binding.filters.root.height
        val covered = binding.searchOverlay.suggestionsCard.visibility == View.VISIBLE || binding.bottomSheet.top < chipsBottom
        binding.filters.root.visibility = if (covered) View.INVISIBLE else View.VISIBLE
        backInSheet.isEnabled = selected != null || sheet.state == BottomSheetBehavior.STATE_EXPANDED
    }

    private fun route(workshop: Workshop) {
        AnalyticsHelper.logEvent("navigate_to_workshop")
        IntentUtils.openNavigation(this, workshop.lat, workshop.lon, workshop.name)
    }

    /** Fills the sheet with [workshop], or with the list again when null. */
    private fun showDetail(workshop: Workshop?) {
        selected = workshop
        workshop?.let { picked ->
            binding.viewDetail.apply {
                root.scrollTo(0, 0)
                distancePlate.show(picked.distance)
                tvInfo.text = listOfNotNull(picked.address, picked.openingHours).filter { it.isNotBlank() }.joinToString("\n")
                btnRoute.setOnClickListener { route(picked) }
                val phone = picked.phone?.takeIf { it.isNotBlank() }
                btnCall.visibility = if (phone == null) View.GONE else View.VISIBLE
                btnCall.setOnClickListener {
                    AnalyticsHelper.logEvent("call_workshop")
                    if (phone != null && !IntentUtils.dialPhoneNumber(this@MainActivity, phone)) {
                        Toast.makeText(this@MainActivity, R.string.error_phone_unavailable, Toast.LENGTH_SHORT).show()
                    }
                }
                btnDetail.setOnClickListener {
                    startActivity(
                        Intent(this@MainActivity, WorkshopDetailActivity::class.java)
                            .putExtra(Constants.EXTRA_WORKSHOP_ID, picked.id)
                    )
                }
            }
            if (sheet.state != BottomSheetBehavior.STATE_HALF_EXPANDED) sheet.state = BottomSheetBehavior.STATE_HALF_EXPANDED
        }
        updateSheetTitle(viewModel.workshops.value.orEmpty())
        updateUIStates()
        renderMarkers()
        onSheetMoved()
    }

    private fun setupFilters() {
        binding.filters.chipPhone.setOnCheckedChangeListener { _, checked -> viewModel.onlyWithPhone = checked }
        binding.filters.chipHours.setOnCheckedChangeListener { _, checked -> viewModel.onlyWithHours = checked }
        viewModel.onlyWithPhone = binding.filters.chipPhone.isChecked
        viewModel.onlyWithHours = binding.filters.chipHours.isChecked
    }

    private fun setupAccountButton() {
        binding.searchOverlay.searchCard.radius = dp(28).toFloat()
        binding.searchOverlay.btnAccount.visibility = View.VISIBLE
        binding.searchOverlay.accountAvatar.tvInitial.textSize = 15f
        binding.searchOverlay.btnAccount.setOnClickListener {
            val loggedIn = (application as com.tambal_ban.TambalBanApp).authRepository.isLoggedIn()
            startActivity(Intent(this, if (loggedIn) ProfileActivity::class.java else LoginActivity::class.java))
        }
    }

    /** The signed-in person's photo or initial; a person icon otherwise. */
    private fun showAccount() {
        val app = application as com.tambal_ban.TambalBanApp
        val loggedIn = app.authRepository.isLoggedIn()
        val avatar = binding.searchOverlay.accountAvatar
        avatar.root.visibility = if (loggedIn) View.VISIBLE else View.GONE
        binding.searchOverlay.ivAccountIcon.visibility = if (loggedIn) View.GONE else View.VISIBLE
        if (!loggedIn) return
        avatar.tvInitial.text = app.authRepository.getUserEmail().orEmpty().take(1).uppercase()
        lifecycleScope.launch {
            val profile = app.profileRepository.getProfile().getOrNull() ?: return@launch
            profile.fullName?.trim()?.takeIf { it.isNotEmpty() }?.let { avatar.tvInitial.text = it.take(1).uppercase() }
            avatar.ivAvatar.load(profile.avatarUrl?.takeIf { it.isNotEmpty() })
        }
    }

    private fun setupMap() {
        binding.mapView.apply {
            setTileSource(TileSourceFactory.MAPNIK)
            setMultiTouchControls(true)
            isTilesScaledToDpi = true // street names stay readable on dense screens
            overlayManager.tilesOverlay.setColorFilter(MapUtils.getColorFilter(isNight()))
            addMapListener(DelayedMapListener(object : MapListener {
                override fun onScroll(event: ScrollEvent?) = false
                override fun onZoom(event: ZoomEvent?): Boolean {
                    renderMarkers()
                    return false
                }
            }, 150))
            zoomController.setVisibility(CustomZoomButtonsController.Visibility.NEVER)
            controller.setZoom(12.0)
            controller.setCenter(GeoPoint(Constants.DEFAULT_LATITUDE, Constants.DEFAULT_LONGITUDE))
        }

        binding.fabMyLocation.setOnClickListener {
            val overlay = myLocationOverlay
            val point = overlay?.myLocation
            when {
                overlay == null -> checkLocationPermission()
                point == null -> Toast.makeText(this, R.string.map_location_not_found, Toast.LENGTH_SHORT).show()
                else -> {
                    binding.mapView.controller.setZoom(Constants.DEFAULT_ZOOM)
                    binding.mapView.controller.animateTo(point)
                }
            }
        }
    }

    private fun setupObservers() {
        viewModel.workshops.observe(this) { workshops ->
            workshopAdapter.submitList(workshops)
            showDetail(null)
            if (viewModel.isSearchResult) workshops.firstOrNull()?.let { binding.mapView.controller.animateTo(GeoPoint(it.lat, it.lon)) }
            updateUIStates()
        }

        viewModel.searchSuggestions.observe(this) { suggestions ->
            if (suggestions.isNotEmpty() && binding.searchOverlay.etSearch.hasFocus()) {
                suggestionAdapter.submitList(suggestions)
                binding.searchOverlay.suggestionsCard.visibility = View.VISIBLE
            } else {
                binding.searchOverlay.suggestionsCard.visibility = View.GONE
            }
        }

        viewModel.isLoading.observe(this) { updateUIStates() }
        viewModel.error.observe(this) { updateUIStates() }

        viewModel.getLocationLiveData().observe(this) { location ->
            viewModel.onLocationUpdated(location)
            if (location != null) {
                if (!hasCenteredOnUser) {
                    binding.mapView.controller.setCenter(GeoPoint(location.latitude, location.longitude))
                    binding.mapView.controller.setZoom(Constants.DEFAULT_ZOOM)
                    hasCenteredOnUser = true
                }
            }
        }
    }

    private fun updateSheetTitle(workshops: List<Workshop>) {
        val picked = selected
        val count = workshops.size
        binding.btnCloseDetail.visibility = if (picked != null) View.VISIBLE else View.GONE
        binding.tvStraightLine.visibility =
            if (picked == null && workshops.any { it.distance != null }) View.VISIBLE else View.GONE
        binding.tvSheetTitle.text = when {
            picked != null -> picked.name
            count == 0 -> getString(if (viewModel.isSearchResult) R.string.title_search_results else R.string.title_nearby_workshops)
            viewModel.isSearchResult -> resources.getQuantityString(R.plurals.search_count, count, count)
            else -> resources.getQuantityString(R.plurals.nearby_count, count, count)
        }
    }

    private fun updateUIStates() {
        val isLoading = viewModel.isLoading.value ?: false
        val error = viewModel.error.value
        val workshops = viewModel.workshops.value ?: emptyList()

        binding.viewDetail.root.visibility = if (selected != null) View.VISIBLE else View.GONE
        if (selected != null) {
            binding.shimmerView.visibility = View.GONE
            binding.rvWorkshopsNearby.visibility = View.GONE
            binding.viewEmptyState.root.visibility = View.GONE
            binding.viewErrorState.root.visibility = View.GONE
            return
        }

        // 1. Loading State
        if (isLoading) {
            binding.shimmerView.startShimmer()
            binding.shimmerView.visibility = View.VISIBLE
            binding.rvWorkshopsNearby.visibility = View.GONE
            binding.viewEmptyState.root.visibility = View.GONE
            binding.viewErrorState.root.visibility = View.GONE
            return
        }
        binding.shimmerView.stopShimmer()
        binding.shimmerView.visibility = View.GONE

        // 2. Error State
        if (error != null) {
            binding.rvWorkshopsNearby.visibility = View.GONE
            binding.viewEmptyState.root.visibility = View.GONE
            binding.viewErrorState.root.visibility = View.VISIBLE
            return
        }
        binding.viewErrorState.root.visibility = View.GONE

        // 3. Empty State
        if (workshops.isEmpty()) {
            binding.rvWorkshopsNearby.visibility = View.GONE
            binding.viewEmptyState.root.visibility = View.VISIBLE
        } else {
            binding.rvWorkshopsNearby.visibility = View.VISIBLE
            binding.viewEmptyState.root.visibility = View.GONE
        }
        binding.viewEmptyState.tvEmptyMessage.setText(
            if (viewModel.workshops.value == null) R.string.map_waiting_location else R.string.empty_no_workshop
        )
    }

    private fun checkLocationPermission() {
        val permissions = arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)
        if (permissions.all { ContextCompat.checkSelfPermission(this, it) == PackageManager.PERMISSION_GRANTED }) {
            enableMyLocation()
        } else {
            locationPermissionRequest.launch(permissions)
        }
    }

    private fun enableMyLocation() {
        if (myLocationOverlay != null) return
        myLocationOverlay = MyLocationNewOverlay(GpsMyLocationProvider(this), binding.mapView).apply {
            val dot = MapUtils.locationDot(this@MainActivity)
            setPersonIcon(dot.bitmap)
            setDirectionIcon(dot.bitmap)
            setPersonAnchor(0.5f, 0.5f)
            setDirectionAnchor(0.5f, 0.5f)
            enableMyLocation()
        }
        binding.mapView.overlays.add(myLocationOverlay)
        viewModel.startLocationUpdates()
    }

    private fun selectWorkshop(workshop: Workshop) {
        showDetail(workshop)
        binding.mapView.controller.animateTo(GeoPoint(workshop.lat, workshop.lon))
    }

    private fun renderMarkers() {
        val map = binding.mapView
        val selectedId = selected?.id
        map.overlays.removeAll(map.overlays.filterIsInstance<Marker>())
        val ring = getColor(R.color.marker_ring)
        val signal = getColor(R.color.signal)
        val ink = getColor(R.color.ink)
        val single = MapUtils.circleIcon(this, 34, 10, signal, ink, 2, ring)
        val gap = if (map.zoomLevelDouble >= Constants.CLUSTER_MAX_ZOOM) 0 else dp(44)
        clusterWorkshops(viewModel.workshops.value.orEmpty(), TileSystem.MapSize(map.zoomLevelDouble), gap, selectedId).forEach { group ->
            val first = group.first()
            val marker = Marker(map).apply {
                position = GeoPoint(first.lat, first.lon)
                icon = when {
                    group.size > 1 -> MapUtils.circleIcon(this@MainActivity, 44, 7, signal, ink, 2, ring, group.size.toString())
                    first.id == selectedId -> MapUtils.selectedMarker(this@MainActivity)
                    else -> single
                }
                setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_CENTER)
                setOnMarkerClickListener { _, _ ->
                    if (group.size > 1) map.controller.animateTo(position, map.zoomLevelDouble + 2, null) else selectWorkshop(first)
                    true
                }
            }
            map.overlays.add(0, marker) // under the location dot; the selected marker ends up above the others
        }
        map.invalidate()
    }

    override fun dispatchTouchEvent(event: MotionEvent): Boolean {
        if (event.action == MotionEvent.ACTION_DOWN) {
            val v = currentFocus
            if (v is EditText) {
                val outRect = Rect()
                v.getGlobalVisibleRect(outRect)
                if (!outRect.contains(event.rawX.toInt(), event.rawY.toInt())) {
                    v.clearFocus()
                    (getSystemService(INPUT_METHOD_SERVICE) as InputMethodManager).hideSoftInputFromWindow(v.windowToken, 0)
                }
            }
        }
        return super.dispatchTouchEvent(event)
    }

    override fun onResume() {
        super.onResume()
        binding.mapView.onResume()
        showAccount()
        val app = application as com.tambal_ban.TambalBanApp
        app.inAppUpdateManager.checkForUpdate(this)
    }
    override fun onPause() { super.onPause(); binding.mapView.onPause() }
    override fun onDestroy() { super.onDestroy(); viewModel.stopLocationUpdates() }
}
