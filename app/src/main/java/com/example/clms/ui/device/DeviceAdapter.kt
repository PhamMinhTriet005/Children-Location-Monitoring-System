package com.example.clms.ui.device

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.core.graphics.toColorInt
import androidx.recyclerview.widget.RecyclerView
import com.example.clms.databinding.ItemDeviceLinearBinding
import com.example.clms.domain.model.ChildDeviceOverview
import com.example.clms.ui.common.CardPalette

/**
 * Linear card adapter rendering tracking devices with live battery and GPS coordinates.
 */
class DeviceAdapter(
    private val onItemClick: (ChildDeviceOverview) -> Unit
) : RecyclerView.Adapter<DeviceAdapter.ViewHolder>() {

    private val items = mutableListOf<ChildDeviceOverview>()

    class ViewHolder(val binding: ItemDeviceLinearBinding) : RecyclerView.ViewHolder(binding.root)

    fun submitList(newItems: List<ChildDeviceOverview>) {
        items.clear()
        items.addAll(newItems)
        notifyDataSetChanged()
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        val binding = ItemDeviceLinearBinding.inflate(
            LayoutInflater.from(parent.context),
            parent,
            false
        )
        return ViewHolder(binding)
    }

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        val item = items[position]
        val colorHex = CardPalette.colors[position % CardPalette.colors.size]
        val batteryText = item.batteryLevel?.let { "$it%" } ?: "--"
        val gpsText = if (item.latitude != null && item.longitude != null) {
            "%.4f, %.4f".format(item.latitude, item.longitude)
        } else {
            "No location yet"
        }

        with(holder.binding) {
            val deviceLabel = item.deviceName?.takeIf { it.isNotBlank() } ?: item.deviceType
            tvTitle.text = item.childName
            tvSubtitle.text = "$deviceLabel • ${item.deviceStatus}"
            tvInfo.text = "Battery: $batteryText  •  GPS: $gpsText"
            tvLocalBadge.visibility = if (item.isLocalDevice) View.VISIBLE else View.GONE
            mcvCardCover.setCardBackgroundColor(colorHex.toColorInt())
            root.setOnClickListener { onItemClick(item) }
        }
    }

    override fun getItemCount(): Int = items.size
}
