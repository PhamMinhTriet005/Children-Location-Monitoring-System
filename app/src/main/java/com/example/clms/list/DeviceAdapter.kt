package com.example.clms.list

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.core.graphics.toColorInt
import androidx.recyclerview.widget.RecyclerView
import com.example.clms.R
import com.example.clms.cardColor
import com.example.clms.model.DeviceItem
import com.google.android.material.card.MaterialCardView

class DeviceAdapter(
    private val items : MutableList<DeviceItem>
): RecyclerView.Adapter<DeviceAdapter.ViewHolder>() {

    class ViewHolder(view: View): RecyclerView.ViewHolder(view) {
        //Maybe use later...
    }

    override fun onCreateViewHolder(
        p0: ViewGroup,
        p1: Int
    ): ViewHolder {
        return ViewHolder(LayoutInflater.from(p0.context)
            .inflate(R.layout.item_device_linear,p0,false))
    }

    override fun onBindViewHolder(
        p0: ViewHolder,
        p1: Int
    ) {
        p0.itemView.findViewById<TextView>(R.id.tvTitle).text = items[p1].title
        p0.itemView.findViewById<TextView>(R.id.tvInfo).text = "Pin: ${items[p1].battery}  •  " +
                "GPS: ${items[p1].latitude}° N, ${items[p1].longitude}° E"
        p0.itemView.findViewById<MaterialCardView>(R.id.mcvCardCover).setBackgroundColor(cardColor[p1 % cardColor.size].toColorInt())

    }

    override fun getItemCount(): Int {
        return items.size
    }
}