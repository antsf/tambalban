package com.tambal_ban.map.ui

import android.graphics.Color
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.tambal_ban.workshop.data.Workshop
import com.tambal_ban.R
import com.tambal_ban.databinding.ItemWorkshopNearbyBinding
import com.tambal_ban.core.ui.show

class NearbyWorkshopAdapter(
    private val onSelect: (Workshop) -> Unit,
    private val onRoute: (Workshop) -> Unit,
    private val onDetail: (Workshop) -> Unit
) : ListAdapter<Workshop, NearbyWorkshopAdapter.ViewHolder>(WorkshopDiffCallback()) {

    var selectedId: String? = null
        set(value) {
            val changed = listOf(field, value)
            field = value
            currentList.forEachIndexed { index, workshop -> if (workshop.id in changed) notifyItemChanged(index) }
        }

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

        fun bind(workshop: Workshop) {
            val selected = workshop.id == selectedId
            binding.apply {
                root.isSelected = selected
                root.setBackgroundColor(if (selected) root.context.getColor(R.color.row_selected) else Color.TRANSPARENT)
                root.setOnClickListener { onSelect(workshop) }

                tvName.text = workshop.name
                distancePlate.show(workshop.distance)

                btnRoute.visibility = if (selected) View.GONE else View.VISIBLE
                selectedActions.visibility = if (selected) View.VISIBLE else View.GONE
                btnRoute.setOnClickListener { onRoute(workshop) }
                btnRouteSelected.setOnClickListener { onRoute(workshop) }
                btnDetail.setOnClickListener { onDetail(workshop) }
            }
        }
    }

    private class WorkshopDiffCallback : DiffUtil.ItemCallback<Workshop>() {
        override fun areItemsTheSame(oldItem: Workshop, newItem: Workshop): Boolean = oldItem.id == newItem.id
        override fun areContentsTheSame(oldItem: Workshop, newItem: Workshop): Boolean = oldItem == newItem
    }
}
