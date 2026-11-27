package com.tambal_ban.workshop.ui

import android.os.Bundle
import android.view.MenuItem
import android.view.View
import androidx.activity.viewModels
import androidx.recyclerview.widget.LinearLayoutManager
import coil.load
import com.tambal_ban.R
import com.tambal_ban.core.ui.BaseActivity
import com.tambal_ban.core.utils.AnalyticsHelper
import com.tambal_ban.core.utils.Constants
import com.tambal_ban.core.utils.IntentUtils
import com.tambal_ban.databinding.ActivityWorkshopDetailBinding
import com.tambal_ban.workshop.data.WorkshopDetailLoad
import com.tambal_ban.workshop.data.WorkshopDetailUIState
import com.tambal_ban.workshop.viewmodel.WorkshopDetailViewModel

class WorkshopDetailActivity : BaseActivity() {

    private lateinit var binding: ActivityWorkshopDetailBinding
    private val viewModel: WorkshopDetailViewModel by viewModels()
    private lateinit var reviewAdapter: ReviewAdapter

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityWorkshopDetailBinding.inflate(layoutInflater)
        setContentView(binding.root)
        applySafeArea(binding.root)

        setupToolbar()
        setupRecyclerView()
        setupListeners()
        setupObservers()

        viewModel.loadWorkshop(intent.getStringExtra(Constants.EXTRA_WORKSHOP_ID))
    }

    private fun setupToolbar() {
        setSupportActionBar(binding.toolbar)
        supportActionBar?.setDisplayHomeAsUpEnabled(true)
        supportActionBar?.setDisplayShowTitleEnabled(false)
    }

    private fun setupListeners() {
        binding.btnCall.setOnClickListener {
            val phone = viewModel.uiState.value?.phoneNumber
            if (phone == null || !IntentUtils.isDialablePhone(phone)) return@setOnClickListener
            AnalyticsHelper.logEvent("call_workshop")
            if (!IntentUtils.dialPhoneNumber(this, phone)) showActionUnavailable()
        }

        binding.btnNavigate.setOnClickListener {
            val workshop = viewModel.workshop.value ?: return@setOnClickListener
            if (!IntentUtils.canNavigateTo(workshop.lat, workshop.lon)) return@setOnClickListener
            AnalyticsHelper.logEvent("navigate_to_workshop")
            if (!IntentUtils.openNavigation(
                    this,
                    workshop.lat,
                    workshop.lon,
                    workshop.name
                )
            ) {
                showActionUnavailable()
            }
        }

        binding.btnDetailRetry.setOnClickListener { viewModel.retryLoading() }
        binding.btnDetailNotFoundBack.setOnClickListener { finish() }
        binding.btnReviewsRetry.setOnClickListener { viewModel.retryReviews() }
    }

    private fun setupRecyclerView() {
        reviewAdapter = ReviewAdapter()
        binding.rvReviews.apply {
            layoutManager = LinearLayoutManager(this@WorkshopDetailActivity)
            adapter = reviewAdapter
        }
    }

    private fun setupObservers() {
        viewModel.loadState.observe(this) { state ->
            renderLoadState(state)
        }

        viewModel.uiState.observe(this) { uiState ->
            uiState?.let { bindUIState(it) }
        }

        viewModel.reviews.observe(this) { reviews ->
            val list = reviews ?: emptyList()
            reviewAdapter.submitList(list)
            val isEmpty = list.isEmpty()
            binding.tvReviewsSection.visibility = if (isEmpty) View.GONE else View.VISIBLE
            binding.rvReviews.visibility = if (isEmpty) View.GONE else View.VISIBLE
        }

        viewModel.reviewsLoadFailed.observe(this) { failed ->
            binding.rowReviewsFailed.visibility = if (failed == true) View.VISIBLE else View.GONE
        }

        viewModel.reviewSubmissionResult.observe(this) { result ->
            if (result?.isSuccess == true) {
                android.widget.Toast.makeText(this, getString(R.string.success_review_sent), android.widget.Toast.LENGTH_SHORT).show()
            } else if (result != null) {
                android.widget.Toast.makeText(this, getString(R.string.error_review_failed), android.widget.Toast.LENGTH_SHORT).show()
            }
        }
    }

    private fun renderLoadState(state: WorkshopDetailLoad?) {
        when (state) {
            is WorkshopDetailLoad.Loading -> {
                binding.scrollContent.visibility = View.GONE
                binding.bottomBar.visibility = View.GONE
                binding.detailProgressBar.visibility = View.VISIBLE
                binding.detailErrorState.visibility = View.GONE
                binding.detailNotFoundState.visibility = View.GONE
                binding.collapsingToolbar.title = ""
            }
            is WorkshopDetailLoad.Content -> {
                binding.detailProgressBar.visibility = View.GONE
                binding.detailErrorState.visibility = View.GONE
                binding.detailNotFoundState.visibility = View.GONE
                binding.scrollContent.visibility = View.VISIBLE
                val phoneUsable = IntentUtils.isDialablePhone(state.uiState.phoneNumber)
                binding.btnCall.isEnabled = phoneUsable
                binding.btnCall.text = getString(
                    if (phoneUsable) R.string.call else R.string.error_phone_unavailable
                )
                binding.bottomBar.visibility = View.VISIBLE
                binding.collapsingToolbar.title = state.uiState.name
            }
            WorkshopDetailLoad.Error -> {
                binding.scrollContent.visibility = View.GONE
                binding.bottomBar.visibility = View.GONE
                binding.detailProgressBar.visibility = View.GONE
                binding.detailErrorState.visibility = View.VISIBLE
                binding.detailNotFoundState.visibility = View.GONE
                binding.collapsingToolbar.title = ""
            }
            WorkshopDetailLoad.NotFound -> {
                binding.scrollContent.visibility = View.GONE
                binding.bottomBar.visibility = View.GONE
                binding.detailProgressBar.visibility = View.GONE
                binding.detailErrorState.visibility = View.GONE
                binding.detailNotFoundState.visibility = View.VISIBLE
                binding.collapsingToolbar.title = ""
            }
            null -> Unit
        }
    }

    private fun showActionUnavailable() {
        android.widget.Toast.makeText(this, getString(R.string.error_action_no_handler), android.widget.Toast.LENGTH_SHORT).show()
    }

    private fun bindUIState(uiState: WorkshopDetailUIState) {
        binding.apply {
            tvWorkshopName.text = uiState.name
            collapsingToolbar.title = uiState.name
            tvFullAddress.text = uiState.fullAddress ?: getString(R.string.detail_address_not_available)

            if (!uiState.city.isNullOrBlank()) {
                val cityProvinceText = if (!uiState.province.isNullOrBlank()) {
                    "${uiState.city}, ${uiState.province}"
                } else {
                    uiState.city
                }
                tvCityProvince.text = cityProvinceText
                rowCityProvince.visibility = View.VISIBLE
            } else {
                rowCityProvince.visibility = View.GONE
            }

            tvPhoneNumber.text = uiState.phoneNumber ?: getString(R.string.error_phone_unavailable)
            tvBusinessHours.text = uiState.openingHours ?: getString(R.string.detail_hours_not_available)

            ivWorkshopImage.load(uiState.imageUrl) {
                placeholder(R.drawable.img_workshop_placeholder)
                error(R.drawable.img_workshop_placeholder)
                listener(
                    onSuccess = { _, _ -> binding.tvImageHint.visibility = View.GONE },
                    onError = { _, _ -> binding.tvImageHint.visibility = View.VISIBLE }
                )
            }
            if (uiState.imageUrl.isNullOrBlank()) {
                binding.tvImageHint.visibility = View.VISIBLE
            }
        }
    }

    override fun onOptionsItemSelected(item: MenuItem): Boolean {
        if (item.itemId == android.R.id.home) {
            onBackPressed()
            return true
        }
        return super.onOptionsItemSelected(item)
    }
}
