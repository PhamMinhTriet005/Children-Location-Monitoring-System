package com.example.clms.model

import android.health.connect.datatypes.units.Percentage

data class DeviceItem(
    val title: String,
    val battery: Percentage,
    val latitude: Double,
    val longitude: Double
)