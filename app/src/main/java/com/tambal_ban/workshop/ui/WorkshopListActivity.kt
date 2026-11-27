package com.tambal_ban.workshop.ui

import android.content.Intent
import android.os.Bundle
import android.view.View
import android.provider.Settings
import com.google.android.material.snackbar.Snackbar
import com.tambal_ban.R
import androidx.activity.viewModels
import androidx.recyclerview.widget.RecyclerView
import android.text.Editable
import android.text.TextWatcher
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import androidx.lifecycle.lifecycleScope
import com.tambal_ban.core.ui.BaseActivity
import com.tambal_ban.core.utils.AnalyticsHelper
import com.tambal_ban.databinding.ActivityWorkshopListBinding
import com.tambal_ban.workshop.viewmodel.WorkshopListViewModel
import kotlinx.coroutines.delay
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

class WorkshopListActivity : BaseActivity() {

    private lateinit var binding: ActivityWorkshopListBinding
    private val viewModel: WorkshopListViewModel by viewModels()
    private lateinit var adapter: WorkshopListAdapter
    private lateinit var adMobManager: com.tambal_ban.core.ads.AdMobManager
    private var displayedContent: WorkshopListContent? = null
    private var paginationError: Snackbar? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityWorkshopListBinding.inflate(layoutInflater)
        setContentView(binding.root)
        applySafeArea(binding.root)

        adMobManager = com.tambal_ban.core.ads.AdMobManager(this)

        setupToolbar()
        setupSearch()
        setupRecyclerView()
        setupObservers()

        // Default: fetch all workshops
        viewModel.fetchAllWorkshops()

        // Load banner ad
        adMobManager.loadBannerAd(binding.adContainer)
    }

    private fun setupToolbar() {
        binding.toolbar.setNavigationOnClickListener { finish() }
    }

    private fun setupSearch() {
        binding.etSearch.setOnEditorActionListener { v, actionId, _ ->
            if (actionId == EditorInfo.IME_ACTION_SEARCH) {
                val query = v.text.toString()
                AnalyticsHelper.logSearch(query)
                viewModel.searchWorkshops(query)
                val imm = getSystemService(INPUT_METHOD_SERVICE) as InputMethodManager
                imm.hideSoftInputFromWindow(v.windowToken, 0)
                true
            } else {
                false
            }
        }

        binding.etSearch.addTextChangedListener(object : TextWatcher {
            private var searchJob: kotlinx.coroutines.Job? = null
            override fun afterTextChanged(s: Editable?) {
                searchJob?.cancel()
                searchJob = lifecycleScope.launch {
                    delay(500)
                    viewModel.searchWorkshops(s?.toString() ?: "")
                }
            }
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
        })
    }

    private fun setupRecyclerView() {
        adapter = WorkshopListAdapter(
            onWorkshopClick = { workshop ->
                val intent = Intent(this, WorkshopDetailActivity::class.java).apply {
                    putExtra(com.tambal_ban.core.utils.Constants.EXTRA_WORKSHOP_ID, workshop.id)
                }
                startActivity(intent)
            },
            adMobManager = adMobManager
        )
        binding.rvWorkshops.adapter = adapter
        // A refresh replaces the whole list; do not animate every card or ad slot.
        binding.rvWorkshops.itemAnimator = null
        binding.btnDiscoveryRecovery.setOnClickListener {
            when (displayedContent?.recovery) {
                WorkshopListRecovery.CLEAR_SEARCH -> binding.etSearch.text?.clear()
                WorkshopListRecovery.RETRY -> viewModel.searchWorkshops(binding.etSearch.text?.toString().orEmpty())
                null -> Unit
            }
        }

        binding.rvWorkshops.addOnScrollListener(object : RecyclerView.OnScrollListener() {
            override fun onScrolled(recyclerView: RecyclerView, dx: Int, dy: Int) {
                super.onScrolled(recyclerView, dx, dy)
                val layoutManager = recyclerView.layoutManager as androidx.recyclerview.widget.LinearLayoutManager
                val visibleItemCount = layoutManager.childCount
                val totalItemCount = layoutManager.itemCount
                val firstVisibleItemPosition = layoutManager.findFirstVisibleItemPosition()

                if ((visibleItemCount + firstVisibleItemPosition) >= totalItemCount && firstVisibleItemPosition >= 0) {
                    viewModel.loadMore()
                }
            }
        })
    }

    private fun setupObservers() {
        viewModel.workshops.observe(this) { workshops ->
            adapter.submitList(workshops)
            renderDiscovery()
            val adSlotCount = workshops.size / 5
            for (slotIndex in 0 until adSlotCount) {
                adMobManager.loadNativeAd { nativeAd ->
                    adapter.updateNativeAd(slotIndex, nativeAd)
                }
            }
        }

        // Re-render on loading completion too: an empty response need not emit a new list.
        viewModel.isLoading.observe(this) { renderDiscovery() }
        viewModel.error.observe(this) { error ->
            renderDiscovery()
            paginationError?.dismiss()
            paginationError = null
            if (error != null && !viewModel.workshops.value.isNullOrEmpty()) {
                paginationError = Snackbar.make(binding.root, R.string.discovery_more_failed, Snackbar.LENGTH_INDEFINITE)
                    .setAction(R.string.action_try_again) { viewModel.loadMore() }
                    .also { it.show() }
            }
        }
    }

    private fun renderDiscovery() {
        val content = workshopListContent(
            isLoading = viewModel.isLoading.value == true,
            hasItems = !viewModel.workshops.value.isNullOrEmpty(),
            hasError = viewModel.error.value != null,
            query = binding.etSearch.text?.toString().orEmpty()
        )
        val durationScale = Settings.Global.getFloat(contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f)
        val loading = content == WorkshopListContent.LOADING
        binding.shimmerView.visibility = if (loading) View.VISIBLE else View.GONE
        binding.tvLoadingStatus.visibility = if (loading) View.VISIBLE else View.GONE
        if (loading && discoveryMotionEnabled(durationScale) && lifecycle.currentState.isAtLeast(androidx.lifecycle.Lifecycle.State.RESUMED)) {
            binding.shimmerView.startShimmer()
        } else {
            binding.shimmerView.stopShimmer()
        }
        binding.rvWorkshops.visibility = if (content == WorkshopListContent.RESULTS) View.VISIBLE else View.GONE
        val showRecovery = content.recovery != null
        binding.emptyState.visibility = if (showRecovery) View.VISIBLE else View.GONE
        val title = when (content) {
            WorkshopListContent.ERROR -> R.string.error_load_failed
            WorkshopListContent.SEARCH_EMPTY -> R.string.discovery_search_empty
            else -> R.string.empty_no_workshop
        }
        val subtitle = when (content) {
            WorkshopListContent.ERROR -> R.string.error_load_subtitle
            WorkshopListContent.SEARCH_EMPTY -> R.string.discovery_search_help
            else -> R.string.discovery_empty_help
        }
        binding.tvDiscoveryTitle.setText(title)
        binding.tvDiscoveryHelp.setText(subtitle)
        binding.btnDiscoveryRecovery.setText(getString(
            if (content == WorkshopListContent.SEARCH_EMPTY) R.string.discovery_clear_search else R.string.action_try_again
        ))
        val reveal = shouldRevealDiscovery(displayedContent, content, durationScale,
            isResumed = lifecycle.currentState.isAtLeast(androidx.lifecycle.Lifecycle.State.RESUMED))
        if (content != displayedContent) {
            listOf(binding.rvWorkshops, binding.emptyState).forEach { view ->
                view.animate().cancel()
                view.alpha = 1f
            }
            if (reveal) {
                val target = if (showRecovery) binding.emptyState else binding.rvWorkshops
                target.alpha = 0f
                target.animate().alpha(1f).setDuration(160L).start()
            }
        }
        displayedContent = content
    }

    override fun onResume() {
        super.onResume()
        renderDiscovery()
        adMobManager.resumeBannerAd()
    }

    override fun onPause() {
        binding.shimmerView.stopShimmer()
        listOf(binding.rvWorkshops, binding.emptyState).forEach { view ->
            view.animate().cancel()
            view.alpha = 1f
        }
        super.onPause()
        adMobManager.pauseBannerAd()
    }

    override fun onDestroy() {
        super.onDestroy()
        adapter.destroyNativeAds()
        adMobManager.destroyBannerAd()
    }
}
