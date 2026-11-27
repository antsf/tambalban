package com.tambal_ban.map.ui

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import coil.load
import coil.transform.RoundedCornersTransformation
import com.tambal_ban.workshop.data.Workshop
import com.tambal_ban.databinding.ItemWorkshopNearbyBinding
import com.tambal_ban.core.utils.GeoUtils
import com.tambal_ban.R

class NearbyWorkshopAdapter(private val onItemClick: (Workshop) -> Unit) :
    ListAdapter<Workshop, NearbyWorkshopAdapter.ViewHolder>(WorkshopDiffCallback()) {

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        val binding = ItemWorkshopNearbyBinding.inflate(
            LayoutInflater.from(parent.context), parent, false
        )
        return ViewHolder(binding)
    }

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        holder.bind(getItem(position))
    }

    inner class ViewHolder(private val binding: ItemWorkshopNearbyBinding) :
        RecyclerView.ViewHolder(binding.root) {

        init {
            binding.root.setOnClickListener {
                @Suppress("DEPRECATION") val position = adapterPosition
                if (position != RecyclerView.NO_POSITION) {
                    onItemClick(getItem(position))
                }
            }
        }

        fun bind(workshop: Workshop) {
            binding.apply {
                tvName.text = workshop.name
                tvAddress.text = workshop.address
                    ?: workshop.city
                    ?: binding.root.context.getString(R.string.detail_address_not_available)
                tvDistance.text = workshop.distance?.let { GeoUtils.formatDistance(it) }.orEmpty()
                tvDistance.visibility = if (workshop.distance != null) View.VISIBLE else View.GONE
                // Public listings have no traceable rating or current opening status.
                tvStatus.visibility = View.GONE

                ivWorkshop.load(workshop.imageUrl) {
                    crossfade(false)
                    placeholder(R.drawable.img_workshop_placeholder)
                    error(R.drawable.img_workshop_placeholder)
                    transformations(RoundedCornersTransformation(16f))
                }
            }
        }
    }

    private class WorkshopDiffCallback : DiffUtil.ItemCallback<Workshop>() {
        override fun areItemsTheSame(oldItem: Workshop, newItem: Workshop): Boolean = oldItem.id == newItem.id
        override fun areContentsTheSame(oldItem: Workshop, newItem: Workshop): Boolean = oldItem == newItem
    }
}
