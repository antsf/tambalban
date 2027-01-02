package com.tambal_ban.workshop.ui

import android.content.Intent
import android.os.Bundle
import android.view.View
import android.widget.Toast
import androidx.activity.viewModels
import androidx.recyclerview.widget.ConcatAdapter
import com.google.android.gms.ads.nativead.NativeAdView
import com.tambal_ban.R
import com.tambal_ban.TambalBanApp
import com.tambal_ban.auth.ui.LoginActivity
import com.tambal_ban.core.ads.AdMobManager
import com.tambal_ban.core.ui.BaseActivity
import com.tambal_ban.core.ui.setup
import com.tambal_ban.core.utils.Constants
import com.tambal_ban.databinding.ActivityWorkshopListBinding
import com.tambal_ban.databinding.ViewListFiltersBinding
import com.tambal_ban.databinding.ViewListFooterBinding
import com.tambal_ban.workshop.viewmodel.WorkshopListViewModel

class WorkshopListActivity : BaseActivity() {

    private lateinit var binding: ActivityWorkshopListBinding
    private lateinit var footer: ViewListFooterBinding
    private val viewModel: WorkshopListViewModel by viewModels()
    private lateinit var adapter: WorkshopListAdapter
    private lateinit var adMobManager: AdMobManager

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityWorkshopListBinding.inflate(layoutInflater)
        setContentView(binding.root)
        applySafeArea(binding.root, bottom = false)
        setupBottomNav(R.id.nav_list)

        adMobManager = (application as TambalBanApp).adMobManager

        setupList()
        setupObservers()
        binding.searchField.searchCard.cardElevation = 0f
        binding.searchField.setup(this, onTextChanged = viewModel::onSearchTextChanged, onSearch = viewModel::searchWorkshops)

        if (savedInstanceState == null) viewModel.fetchAllWorkshops()
        adMobManager.loadBannerAd(this, binding.adContainer)
    }

    private fun setupList() {
        adapter = WorkshopListAdapter(
            onWorkshopClick = { workshop ->
                startActivity(
                    Intent(this, WorkshopDetailActivity::class.java).putExtra(Constants.EXTRA_WORKSHOP_ID, workshop.id)
                )
            },
            adMobManager = adMobManager
        )
        val filters = ViewListFiltersBinding.inflate(layoutInflater, binding.rvWorkshops, false)
        filters.chipPhone.isChecked = viewModel.onlyWithPhone
        filters.chipHours.isChecked = viewModel.onlyWithHours
        filters.chipPhone.setOnCheckedChangeListener { _, checked -> viewModel.onlyWithPhone = checked }
        filters.chipHours.setOnCheckedChangeListener { _, checked -> viewModel.onlyWithHours = checked }

        footer = ViewListFooterBinding.inflate(layoutInflater, binding.rvWorkshops, false)
        binding.btnAdd.setOnClickListener {
            val loggedIn = (application as TambalBanApp).authRepository.isLoggedIn()
            startActivity(Intent(this, if (loggedIn) AddWorkshopActivity::class.java else LoginActivity::class.java))
        }
        binding.rvWorkshops.adapter = ConcatAdapter(SingleViewAdapter(filters.root), adapter, SingleViewAdapter(footer.root))
        keepAddButtonOffAds()
    }

    /** Before each frame, so that it follows scrolling as well as an ad arriving. */
    private fun keepAddButtonOffAds() {
        val gap = (8 * resources.displayMetrics.density).toInt()
        binding.rvWorkshops.viewTreeObserver.addOnPreDrawListener {
            val list = binding.rvWorkshops
            val ads = (0 until list.childCount).map(list::getChildAt)
                .filter { it is NativeAdView && it.height > 0 }
                .map { list.top + it.top to list.top + it.bottom }
            val lift = -fabLift(binding.btnAdd.top, binding.btnAdd.bottom, ads, gap).toFloat()
            if (binding.btnAdd.translationY != lift) binding.btnAdd.translationY = lift
            true
        }
    }

    private fun setupObservers() {
        viewModel.workshops.observe(this) { workshops ->
            adapter.submitList(workshops)
            showState()
        }
        viewModel.isLoading.observe(this) { showState() }
        viewModel.error.observe(this) { error ->
            error?.let { Toast.makeText(this, it, Toast.LENGTH_LONG).show() }
        }
    }

    private fun showState() {
        val loading = viewModel.isLoading.value == true
        val workshops = viewModel.workshops.value.orEmpty()
        footer.shimmerView.visibility = if (loading) View.VISIBLE else View.GONE
        footer.tvEmpty.visibility = if (!loading && workshops.isEmpty()) View.VISIBLE else View.GONE
        footer.groupCredit.visibility = if (loading) View.GONE else View.VISIBLE
        binding.tvResultCount.text = when {
            loading -> getString(R.string.list_loading)
            workshops.any { it.distance != null } -> getString(R.string.list_count_nearest, workshops.size)
            else -> getString(R.string.list_count, workshops.size)
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        adapter.destroyNativeAds()
    }
}
