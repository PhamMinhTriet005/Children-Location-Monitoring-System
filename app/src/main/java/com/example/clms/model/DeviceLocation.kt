package com.example.clms.model

data class DeviceLocation(
    val latitude: Double,
    val longitude: Double,
    val timestamp: Long,
    val accuracy: Float
)
