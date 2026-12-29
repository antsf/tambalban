package com.tambal_ban.map.ui
import com.tambal_ban.map.ui.* 
import com.tambal_ban.map.viewmodel.* 

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.drawable.BitmapDrawable
import android.os.Bundle
import android.provider.Settings
import android.view.MotionEvent
import android.view.View
import android.view.accessibility.AccessibilityManager
import android.view.inputmethod.InputMethodManager
import android.widget.EditText
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.core.content.ContextCompat
import androidx.core.content.res.ResourcesCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.tambal_ban.R
import com.tambal_ban.core.utils.AnalyticsHelper
import com.tambal_ban.workshop.data.Workshop
import com.tambal_ban.databinding.ActivityMainBinding
import com.tambal_ban.core.utils.Constants
import com.tambal_ban.core.utils.IntentUtils
import com.tambal_ban.core.utils.MapUtils
import com.tambal_ban.workshop.ui.WorkshopDetailActivity
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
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
        adMobManager.loadBannerAd(binding.adContainer)
    }

    private fun setupSearch() {
        binding.searchOverlay.etSearch.addTextChangedListener(object : android.text.TextWatcher {
            override fun afterTextChanged(s: android.text.Editable?) {
                val query = s?.toString() ?: ""
                viewModel.onSearchTextChanged(query)
                binding.searchOverlay.btnClearSearch.visibility = if (query.isEmpty()) View.INVISIBLE else View.VISIBLE
                if (query.isEmpty()) binding.searchOverlay.suggestionsCard.visibility = View.GONE
            }
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
        })

        binding.searchOverlay.btnClearSearch.setOnClickListener {
            binding.searchOverlay.etSearch.text.clear()
            binding.searchOverlay.etSearch.requestFocus()
        }

        binding.searchOverlay.etSearch.setOnFocusChangeListener { _, focused ->
            binding.searchOverlay.searchCard.strokeWidth = dp(if (focused) 4 else 2)
            binding.searchOverlay.searchCard.strokeColor = getColor(if (focused) R.color.accent else R.color.outline)
        }
        animateSearchHint()

        binding.searchOverlay.etSearch.setOnEditorActionListener { v, actionId, _ ->
            if (actionId == android.view.inputmethod.EditorInfo.IME_ACTION_SEARCH) {
                val imm = getSystemService(INPUT_METHOD_SERVICE) as InputMethodManager
                imm.hideSoftInputFromWindow(v.windowToken, 0)
                
                binding.searchOverlay.etSearch.clearFocus()
                binding.searchOverlay.suggestionsCard.visibility = View.GONE
                val query = v.text.toString()
                AnalyticsHelper.logSearch(query)
                viewModel.searchWorkshops(query)
                true
            } else {
                false
            }
        }

        suggestionAdapter = SearchSuggestionAdapter { workshop ->
            binding.searchOverlay.etSearch.setText(workshop.name)
            binding.searchOverlay.etSearch.clearFocus()
            binding.searchOverlay.suggestionsCard.visibility = View.GONE
            val imm = getSystemService(INPUT_METHOD_SERVICE) as InputMethodManager
            imm.hideSoftInputFromWindow(binding.searchOverlay.etSearch.windowToken, 0)
            
            viewModel.showWorkshop(workshop)
        }

        binding.searchOverlay.rvSuggestions.adapter = suggestionAdapter
    }

    /** Types example searches into the empty field, until it is used. */
    private fun animateSearchHint() {
        val examples = resources.getStringArray(R.array.search_examples)
        val field = binding.searchOverlay.etSearch
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.RESUMED) {
                val motionOff = Settings.Global.getFloat(contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f
                val screenReader = getSystemService(AccessibilityManager::class.java).isTouchExplorationEnabled
                field.hint = getString(R.string.search_hint)
                if (motionOff || screenReader) return@repeatOnLifecycle
                delay(1200)
                var next = 0
                while (true) {
                    val example = examples[next++ % examples.size]
                    for (length in (1..example.length) + (example.length - 1 downTo 0)) {
                        if (field.hasFocus() || field.text.isNotEmpty()) {
                            field.hint = getString(R.string.search_hint)
                            while (field.hasFocus() || field.text.isNotEmpty()) delay(400)
                            break
                        }
                        field.hint = getString(R.string.search_hint_example, example.take(length))
                        delay(if (length == example.length) 1600 else 80)
                    }
                }
            }
        }
    }

    private fun setupBottomSheet() {
        val behavior = com.google.android.material.bottomsheet.BottomSheetBehavior.from(binding.bottomSheet)
        behavior.peekHeight = (resources.displayMetrics.density * 328).toInt()
        behavior.state = com.google.android.material.bottomsheet.BottomSheetBehavior.STATE_COLLAPSED

        workshopAdapter = NearbyWorkshopAdapter(
            onSelect = ::selectWorkshop,
            onRoute = { IntentUtils.openNavigation(this, it.lat, it.lon, it.name) },
            onDetail = { workshop ->
                startActivity(
                    Intent(this, WorkshopDetailActivity::class.java).putExtra(Constants.EXTRA_WORKSHOP_ID, workshop.id)
                )
            }
        )

        binding.rvWorkshopsNearby.apply {
            layoutManager = androidx.recyclerview.widget.LinearLayoutManager(this@MainActivity)
            adapter = workshopAdapter
        }
    }

    private fun setupMap() {
        binding.mapView.apply {
            setTileSource(TileSourceFactory.MAPNIK)
            setMultiTouchControls(true)
            isTilesScaledToDpi = true // street names stay readable on dense screens
            setMapCenterOffset(0, -dp(130)) // the middle of what the sheet leaves visible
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
            myLocationOverlay?.myLocation?.let { point ->
                binding.mapView.controller.setCenter(point)
                binding.mapView.controller.setZoom(Constants.DEFAULT_ZOOM)
            }
        }
    }

    private fun setupObservers() {
        viewModel.workshops.observe(this) { workshops ->
            workshopAdapter.selectedId = workshops.firstOrNull()?.id
            workshopAdapter.submitList(workshops)
            renderMarkers()
            updateSheetTitle(workshops)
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
                binding.fabMyLocation.visibility = View.VISIBLE
                if (!hasCenteredOnUser) {
                    binding.mapView.controller.setCenter(GeoPoint(location.latitude, location.longitude))
                    binding.mapView.controller.setZoom(Constants.DEFAULT_ZOOM)
                    hasCenteredOnUser = true
                }
            }
        }
    }

    private fun updateSheetTitle(workshops: List<Workshop>) {
        val count = workshops.size
        binding.tvStraightLine.visibility = if (workshops.any { it.distance != null }) View.VISIBLE else View.GONE
        binding.tvSheetTitle.text = when {
            count == 0 -> getString(if (viewModel.isSearchResult) R.string.title_search_results else R.string.title_nearby_workshops)
            viewModel.isSearchResult -> resources.getQuantityString(R.plurals.search_count, count, count)
            else -> resources.getQuantityString(R.plurals.nearby_count, count, count)
        }
    }

    private fun updateUIStates() {
        val isLoading = viewModel.isLoading.value ?: false
        val error = viewModel.error.value
        val workshops = viewModel.workshops.value ?: emptyList()
        val isSearching = binding.searchOverlay.etSearch.text.isNotEmpty()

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

        // 4. Global Sheet Visibility
        val behavior = com.google.android.material.bottomsheet.BottomSheetBehavior.from(binding.bottomSheet)
        if (workshops.isEmpty() && !isSearching && !isLoading) {
            behavior.state = com.google.android.material.bottomsheet.BottomSheetBehavior.STATE_HIDDEN
        } else if (behavior.state == com.google.android.material.bottomsheet.BottomSheetBehavior.STATE_HIDDEN) {
            behavior.state = com.google.android.material.bottomsheet.BottomSheetBehavior.STATE_COLLAPSED
        }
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
            val dot = circleIcon(20, 3, getColor(R.color.user_location), Color.WHITE, 7, 0x472563EB)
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
        workshopAdapter.selectedId = workshop.id
        renderMarkers()
        binding.mapView.controller.animateTo(GeoPoint(workshop.lat, workshop.lon))
        val index = workshopAdapter.currentList.indexOfFirst { it.id == workshop.id }
        if (index != -1) binding.rvWorkshopsNearby.smoothScrollToPosition(index)
    }

    private fun renderMarkers() {
        val map = binding.mapView
        val selectedId = workshopAdapter.selectedId
        map.overlays.removeAll(map.overlays.filterIsInstance<Marker>())
        val ring = getColor(R.color.marker_ring)
        val signal = getColor(R.color.signal)
        val ink = getColor(R.color.ink)
        val single = circleIcon(34, 10, signal, ink, 2, ring)
        val gap = if (map.zoomLevelDouble >= Constants.CLUSTER_MAX_ZOOM) 0 else dp(44)
        clusterWorkshops(viewModel.workshops.value.orEmpty(), TileSystem.MapSize(map.zoomLevelDouble), gap, selectedId).forEach { group ->
            val first = group.first()
            val marker = Marker(map).apply {
                position = GeoPoint(first.lat, first.lon)
                icon = when {
                    group.size > 1 -> circleIcon(44, 7, signal, ink, 2, ring, group.size.toString())
                    first.id == selectedId -> circleIcon(48, 13, signal, ink, 4, signal)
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

    /** A disc with a rim inside [sizeDp] and a ring around it: the tyre marker, a cluster, or the location dot. */
    private fun circleIcon(sizeDp: Int, rimDp: Int, fill: Int, rim: Int, ringDp: Int, ring: Int, text: String? = null): BitmapDrawable {
        val radius = dp(sizeDp) / 2f
        val center = radius + dp(ringDp)
        val bitmap = Bitmap.createBitmap((center * 2).toInt(), (center * 2).toInt(), Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        canvas.drawCircle(center, center, center, paint.apply { color = ring })
        canvas.drawCircle(center, center, radius, paint.apply { color = rim })
        canvas.drawCircle(center, center, radius - dp(rimDp), paint.apply { color = fill })
        if (text != null) {
            paint.color = rim
            paint.textAlign = Paint.Align.CENTER
            paint.typeface = ResourcesCompat.getFont(this, R.font.passion_one)
            paint.textSize = dp(if (text.length > 2) 16 else 20).toFloat()
            canvas.drawText(text, center, center - (paint.ascent() + paint.descent()) / 2, paint)
        }
        return BitmapDrawable(resources, bitmap)
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    private fun isNight(): Boolean =
        resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK == Configuration.UI_MODE_NIGHT_YES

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
        app.adMobManager.resumeBannerAd()
        app.inAppUpdateManager.checkForUpdate(this)
    }
    override fun onPause() { super.onPause(); binding.mapView.onPause(); (application as com.tambal_ban.TambalBanApp).adMobManager.pauseBannerAd() }
    override fun onDestroy() { super.onDestroy(); viewModel.stopLocationUpdates(); (application as com.tambal_ban.TambalBanApp).adMobManager.destroyBannerAd() }
}
