package com.tambal_ban.workshop.ui

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.recyclerview.widget.RecyclerView
import coil.load
import com.google.android.gms.ads.nativead.NativeAd
import com.tambal_ban.R
import com.tambal_ban.core.ads.AdMobManager
import com.tambal_ban.core.ui.show
import com.tambal_ban.databinding.AdNativeBinding
import com.tambal_ban.databinding.ItemWorkshopCardBinding
import com.tambal_ban.workshop.data.Workshop

class WorkshopListAdapter(
    private val onWorkshopClick: (Workshop) -> Unit,
    private val adMobManager: AdMobManager
) : RecyclerView.Adapter<RecyclerView.ViewHolder>() {

    companion object {
        private const val VIEW_TYPE_WORKSHOP = 0
        private const val VIEW_TYPE_NATIVE_AD = 1
        private const val AD_INTERVAL = 5
    }

    private var workshops: List<Workshop> = emptyList()
    private val nativeAds: MutableList<NativeAd?> = mutableListOf()
    private val requestedSlots = mutableSetOf<Int>()

    fun submitList(newList: List<Workshop>) {
        workshops = newList
        val slotCount = workshops.size / AD_INTERVAL
        // Resize nativeAds list to match slot count, preserving loaded ads
        while (nativeAds.size < slotCount) nativeAds.add(null)
        while (nativeAds.size > slotCount) {
            nativeAds.removeAt(nativeAds.lastIndex)?.destroy()
            requestedSlots.remove(nativeAds.size)
        }
        notifyDataSetChanged()
    }

    /** Asks for an ad only when its slot comes on screen: the list holds hundreds of workshops. */
    private fun requestAd(slot: Int) {
        if (!requestedSlots.add(slot)) return
        adMobManager.loadNativeAd { ad ->
            if (ad != null && slot < nativeAds.size) {
                nativeAds[slot] = ad
                notifyItemChanged((slot + 1) * AD_INTERVAL + slot)
            } else {
                ad?.destroy() // the slot, or the whole screen, is gone
            }
        }
    }

    fun destroyNativeAds() {
        nativeAds.forEach { it?.destroy() }
        nativeAds.clear()
        requestedSlots.clear()
    }

    override fun getItemViewType(position: Int): Int {
        // A native ad slot appears at positions where (position % (AD_INTERVAL + 1)) == AD_INTERVAL
        // i.e., every 6th item starting at index 4: positions 4, 10, 16, ...
        return if ((position + 1) % (AD_INTERVAL + 1) == 0) VIEW_TYPE_NATIVE_AD else VIEW_TYPE_WORKSHOP
    }

    override fun getItemCount(): Int {
        val adSlotCount = workshops.size / AD_INTERVAL
        return workshops.size + adSlotCount
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RecyclerView.ViewHolder {
        return when (viewType) {
            VIEW_TYPE_NATIVE_AD -> {
                val binding = AdNativeBinding.inflate(
                    LayoutInflater.from(parent.context),
                    parent,
                    false
                )
                NativeAdViewHolder(binding)
            }
            else -> {
                val binding = ItemWorkshopCardBinding.inflate(
                    LayoutInflater.from(parent.context),
                    parent,
                    false
                )
                WorkshopViewHolder(binding)
            }
        }
    }

    override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int) {
        when (holder) {
            is WorkshopViewHolder -> {
                // Map adapter position to workshop index, skipping ad slots
                val workshopIndex = position - position / (AD_INTERVAL + 1)
                if (workshopIndex < workshops.size) {
                    holder.bind(workshops[workshopIndex])
                }
            }
            is NativeAdViewHolder -> {
                // Slot index: which ad position this is (0-based)
                val slotIndex = position / (AD_INTERVAL + 1)
                holder.bind(nativeAds.getOrNull(slotIndex))
                requestAd(slotIndex)
            }
        }
    }

    inner class WorkshopViewHolder(private val binding: ItemWorkshopCardBinding) :
        RecyclerView.ViewHolder(binding.root) {

        fun bind(workshop: Workshop) {
            binding.apply {
                tvName.text = workshop.name
                val address = workshop.address?.takeIf { it.isNotBlank() } ?: workshop.city.orEmpty()
                tvAddress.text = address
                tvAddress.visibility = if (address.isEmpty()) View.GONE else View.VISIBLE
                distancePlate.show(workshop.distance)

                val photo = workshop.imageUrl?.takeIf { it.isNotBlank() }
                ivWorkshop.visibility = if (photo == null) View.GONE else View.VISIBLE
                ivChevron.visibility = if (photo == null) View.VISIBLE else View.GONE
                ivWorkshop.load(photo) {
                    crossfade(true)
                    placeholder(R.drawable.bg_placeholder_workshop)
                    error(R.drawable.bg_placeholder_workshop)
                }

                root.setOnClickListener { onWorkshopClick(workshop) }
            }
        }
    }

    inner class NativeAdViewHolder(private val binding: AdNativeBinding) :
        RecyclerView.ViewHolder(binding.root) {

        fun bind(ad: NativeAd?) {
            // Hiding the row itself would leave its height in the list, so hide what is inside.
            binding.root.getChildAt(0).visibility = if (ad == null) View.GONE else View.VISIBLE
            if (ad == null) return
            adMobManager.populateNativeAdView(ad, binding.root)
        }
    }
}
