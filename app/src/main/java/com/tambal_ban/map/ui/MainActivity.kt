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
import android.view.ViewGroup
import androidx.core.view.ViewCompat
import android.view.inputmethod.InputMethodManager
import android.widget.EditText
import android.widget.Toast
import androidx.activity.OnBackPressedCallback
import com.google.android.material.bottomsheet.BottomSheetBehavior
import com.tambal_ban.core.ui.show
import com.tambal_ban.core.utils.AnalyticsHelper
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
    private var searching = false
    private var appliedQuery = ""
    private val history by lazy { SearchHistory(this) }
    private val backInSearch = object : OnBackPressedCallback(false) {
        override fun handleOnBackPressed() = cancelSearch()
    }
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
        setupSearch() // after the sheet, so Back leaves the search first
        setupFilters()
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
        val field = binding.searchOverlay
        field.setup(
            this,
            onTextChanged = { query ->
                viewModel.onSearchTextChanged(query)
                // Emptying the field brings the nearby list back, so Back has no search to restore
                if (query.isEmpty()) appliedQuery = ""
                showSearchRows()
            },
            onSearch = { query ->
                appliedQuery = query
                closeSearch()
                viewModel.searchWorkshops(query)
            },
            onFocused = ::openSearch
        )
        field.searchCard.radius = dp(28).toFloat()
        field.btnSearchIcon.setOnClickListener { cancelSearch() }
        field.btnSearchIcon.isClickable = false
        // A page, not a card floating over the map
        field.suggestionsCard.cardElevation = 0f
        field.suggestionsCard.setCardBackgroundColor(getColor(R.color.surface))
        onBackPressedDispatcher.addCallback(this, backInSearch)

        suggestionAdapter = SearchSuggestionAdapter(
            onSuggestionClick = { workshop ->
                history.add(workshop)
                appliedQuery = workshop.name
                field.etSearch.setText(workshop.name)
                closeSearch()
                viewModel.showWorkshop(workshop)
                showDetail(workshop)
                binding.mapView.controller.animateTo(GeoPoint(workshop.lat, workshop.lon))
            },
            onHeadingAction = {
                history.clear()
                showSearchRows()
            }
        )
        field.rvSuggestions.adapter = suggestionAdapter
    }

    /** The search page covers the map, the sheet, the banner and the bottom navigation. */
    private fun openSearch() {
        if (searching) return
        searching = true
        backInSearch.isEnabled = true
        binding.searchOverlay.btnSearchIcon.apply {
            setImageResource(R.drawable.ic_arrow_back)
            contentDescription = getString(R.string.action_back)
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_YES
            isClickable = true
        }
        binding.topBar.setBackgroundColor(getColor(R.color.surface))
        binding.topBar.isClickable = true
        binding.topBar.layoutParams = binding.topBar.layoutParams.apply { height = ViewGroup.LayoutParams.MATCH_PARENT }
        binding.searchOverlay.suggestionsCard.visibility = View.VISIBLE
        setBehindSearch(visible = false)
        showSearchRows()
        // Focus can come from the clear button, which does not bring the keyboard up by itself
        binding.searchOverlay.etSearch.post {
            getSystemService(InputMethodManager::class.java).showSoftInput(binding.searchOverlay.etSearch, 0)
        }
    }

    private fun closeSearch() {
        if (!searching) return
        searching = false
        backInSearch.isEnabled = false
        binding.searchOverlay.btnSearchIcon.apply {
            setImageResource(R.drawable.ic_search)
            contentDescription = null
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
            isClickable = false
        }
        binding.topBar.background = null
        binding.topBar.isClickable = false
        binding.topBar.layoutParams = binding.topBar.layoutParams.apply { height = ViewGroup.LayoutParams.WRAP_CONTENT }
        binding.searchOverlay.suggestionsCard.visibility = View.GONE
        binding.searchOverlay.etSearch.clearFocus()
        getSystemService(InputMethodManager::class.java).hideSoftInputFromWindow(binding.root.windowToken, 0)
        setBehindSearch(visible = true)
    }

    /** Leaving without picking anything puts back what the field said before. */
    private fun cancelSearch() {
        closeSearch()
        val field = binding.searchOverlay.etSearch
        if (field.text.toString() != appliedQuery) field.setText(appliedQuery)
    }

    private fun setBehindSearch(visible: Boolean) {
        val visibility = if (visible) View.VISIBLE else View.GONE
        binding.adSlot.visibility = visibility
        // INVISIBLE, so a screen reader skips them and the sheet keeps its position
        binding.bottomSheet.visibility = if (visible) View.VISIBLE else View.INVISIBLE
        findViewById<View>(R.id.bottomNav).visibility = visibility
        ViewCompat.requestApplyInsets(binding.root)
        onSheetMoved()
    }

    override fun showsBottomNav(): Boolean = !searching

    /** History and what is near before two letters are typed, matches after. */
    private fun showSearchRows() {
        if (!searching) return
        val rows: List<SearchRow> = if (binding.searchOverlay.etSearch.text.length < 2) {
            val recent = history.all().map(viewModel::withDistance)
            val near = viewModel.nearby.take(5)
            buildList<SearchRow> {
                if (recent.isNotEmpty()) {
                    add(SearchRow.Heading(getString(R.string.search_recent), getString(R.string.search_clear_recent)))
                    recent.forEach { add(SearchRow.Place(it, R.drawable.ic_schedule)) }
                }
                if (near.isNotEmpty()) {
                    add(SearchRow.Heading(getString(R.string.search_nearby)))
                    near.forEach { add(SearchRow.Place(it, R.drawable.ic_marker_pin)) }
                }
            }
        } else {
            val found = viewModel.searchSuggestions.value
            when {
                found == null -> emptyList()
                found.isEmpty() -> listOf(SearchRow.Heading(getString(R.string.empty_no_workshop)))
                else -> found.map { SearchRow.Place(viewModel.withDistance(it), R.drawable.ic_search) }
            }
        }
        suggestionAdapter.submitList(rows)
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
        binding.bottomSheet.addOnLayoutChangeListener { view, _, _, _, _, _, _, _, _ -> view.post { onSheetMoved() } }
        binding.sheetHeader.addOnLayoutChangeListener { header, _, _, _, _, _, _, _, _ ->
            header.post { if (sheet.peekHeight != header.height) sheet.peekHeight = header.height }
        }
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
        if (!binding.bottomSheet.isLaidOut) return // its position means nothing yet
        // Nearly fully open, the button and the credit would sit on the search field
        val visibility = if (searching || binding.bottomSheet.top < parent.height * 0.4f) View.INVISIBLE else View.VISIBLE
        binding.fabMyLocation.visibility = visibility
        binding.tvAttribution.visibility = visibility
        // The chips give way to the search page, and to the sheet once it reaches them
        val chipsBottom = binding.searchOverlay.searchCard.height + dp(20) + binding.filters.root.height
        binding.filters.root.visibility = when {
            searching -> View.GONE
            binding.bottomSheet.top < chipsBottom -> View.INVISIBLE
            else -> View.VISIBLE
        }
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

        viewModel.searchSuggestions.observe(this) { showSearchRows() }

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
        showDetail(null) // draws the sheet before any list arrives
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
        val waiting = viewModel.workshops.value == null
        binding.viewEmptyState.tvEmptyMessage.setText(if (waiting) R.string.map_waiting_location else R.string.empty_no_workshop)
        binding.viewEmptyState.tvEmptyHint.visibility = if (waiting) View.GONE else View.VISIBLE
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
        val app = application as com.tambal_ban.TambalBanApp
        app.inAppUpdateManager.checkForUpdate(this)
    }
    override fun onPause() { super.onPause(); binding.mapView.onPause() }
    override fun onDestroy() { super.onDestroy(); viewModel.stopLocationUpdates() }
}
