package com.example.clms.list

import android.graphics.Color
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import com.example.clms.R
import com.example.clms.model.DashboardItem
import androidx.core.graphics.toColorInt
import com.google.android.material.card.MaterialCardView

class DashboardAdapter(
    val items : MutableList<DashboardItem>
) : RecyclerView.Adapter<DashboardAdapter.ViewHolder>() {

    private val cardColor = listOf(
        "#FF5722",
        "#2196F3",
        "#4CAF50",
        "#FFC107",
        "#9C27B0",
        "#fc0fc0",
        "#808000"
    )
    class ViewHolder(view: View) : RecyclerView.ViewHolder(view) {
      //Maybe use later...
    }

    override fun onCreateViewHolder(
        p0: ViewGroup,
        p1: Int
    ): ViewHolder {
        return ViewHolder(
            LayoutInflater.from(p0.context).inflate(R.layout.item_dashboard_grid,p0, false)
        )
    }

    override fun onBindViewHolder(
        p0: ViewHolder,
        p1: Int
    ) {
        p0.itemView.findViewById<TextView>(R.id.tvDashboardTitle).text = items[p1].title
        val colorRes = p1 % cardColor.size
        p0.itemView.findViewById<MaterialCardView>(R.id.mcvCardCover).setBackgroundColor(cardColor[colorRes].toColorInt())
    }

    override fun getItemCount(): Int {
        return items.size
    }
}