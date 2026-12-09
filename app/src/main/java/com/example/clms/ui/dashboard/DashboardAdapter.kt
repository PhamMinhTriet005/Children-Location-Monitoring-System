package com.example.clms.ui.dashboard

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.core.graphics.toColorInt
import androidx.recyclerview.widget.RecyclerView
import com.example.clms.databinding.ItemDashboardGridBinding
import com.example.clms.domain.model.ChildDeviceOverview
import com.example.clms.ui.common.CardPalette

/**
 * Grid adapter rendering registered child devices on [DashboardActivity].
 */
class DashboardAdapter(
    private val onItemClick: (ChildDeviceOverview) -> Unit,
    private val onMoreClick: (ChildDeviceOverview, View) -> Unit
) : RecyclerView.Adapter<DashboardAdapter.ViewHolder>() {

    private val items = mutableListOf<ChildDeviceOverview>()

    class ViewHolder(val binding: ItemDashboardGridBinding) : RecyclerView.ViewHolder(binding.root)

    fun submitList(newItems: List<ChildDeviceOverview>) {
        items.clear()
        items.addAll(newItems)
        notifyDataSetChanged()
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        val binding = ItemDashboardGridBinding.inflate(
            LayoutInflater.from(parent.context),
            parent,
            false
        )
        return ViewHolder(binding)
    }

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        val item = items[position]
        val colorHex = CardPalette.colors[position % CardPalette.colors.size]
        with(holder.binding) {
            val deviceLabel = item.deviceName?.takeIf { it.isNotBlank() } ?: item.deviceType
            tvDashboardTitle.text = item.childName
            tvDashboardSubtitle.text = "$deviceLabel • ${item.deviceStatus}"
            mcvCardCover.setCardBackgroundColor(colorHex.toColorInt())
            tvCardBadge.visibility = if (item.isLocalDevice) View.VISIBLE else View.GONE
            root.setOnClickListener { onItemClick(item) }
            ibMore.setOnClickListener { anchor -> onMoreClick(item, anchor) }
        }
    }

    override fun getItemCount(): Int = items.size
}
