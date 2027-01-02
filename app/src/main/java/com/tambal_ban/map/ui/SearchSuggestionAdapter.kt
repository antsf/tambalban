package com.tambal_ban.map.ui

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.annotation.DrawableRes
import androidx.recyclerview.widget.RecyclerView
import com.tambal_ban.core.utils.GeoUtils
import com.tambal_ban.databinding.ItemSearchHeaderBinding
import com.tambal_ban.databinding.ItemSearchSuggestionBinding
import com.tambal_ban.workshop.data.Workshop

/** A line of the search page: a heading (or a notice) with an optional action, or a workshop. */
sealed interface SearchRow {
    data class Heading(val title: String, val action: String? = null) : SearchRow
    data class Place(val workshop: Workshop, @DrawableRes val icon: Int) : SearchRow
}

class SearchSuggestionAdapter(
    private val onSuggestionClick: (Workshop) -> Unit,
    private val onHeadingAction: () -> Unit
) : RecyclerView.Adapter<RecyclerView.ViewHolder>() {

    private var rows: List<SearchRow> = emptyList()

    fun submitList(newList: List<SearchRow>) {
        rows = newList
        notifyDataSetChanged()
    }

    override fun getItemViewType(position: Int): Int = if (rows[position] is SearchRow.Heading) 0 else 1

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RecyclerView.ViewHolder {
        val inflater = LayoutInflater.from(parent.context)
        return if (viewType == 0) HeadingHolder(ItemSearchHeaderBinding.inflate(inflater, parent, false))
        else PlaceHolder(ItemSearchSuggestionBinding.inflate(inflater, parent, false))
    }

    override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int) {
        when (val row = rows[position]) {
            is SearchRow.Heading -> (holder as HeadingHolder).bind(row)
            is SearchRow.Place -> (holder as PlaceHolder).bind(row)
        }
    }

    override fun getItemCount(): Int = rows.size

    private inner class HeadingHolder(private val binding: ItemSearchHeaderBinding) :
        RecyclerView.ViewHolder(binding.root) {
        fun bind(row: SearchRow.Heading) {
            binding.tvHeading.text = row.title
            binding.tvAction.text = row.action
            binding.tvAction.visibility = if (row.action == null) View.GONE else View.VISIBLE
            binding.tvAction.setOnClickListener { onHeadingAction() }
        }
    }

    private inner class PlaceHolder(private val binding: ItemSearchSuggestionBinding) :
        RecyclerView.ViewHolder(binding.root) {
        fun bind(row: SearchRow.Place) {
            val workshop = row.workshop
            binding.ivSuggestionIcon.setImageResource(row.icon)
            binding.tvSuggestionName.text = workshop.name
            binding.tvSuggestionAddress.text = listOfNotNull(
                workshop.distance?.let(GeoUtils::formatDistance),
                workshop.address ?: workshop.city
            ).filter { it.isNotBlank() }.joinToString(" · ")
            binding.root.setOnClickListener { onSuggestionClick(workshop) }
        }
    }
}
