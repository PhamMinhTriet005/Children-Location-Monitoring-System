package com.example.clms.sensor

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorManager
import androidx.core.content.ContextCompat.getSystemService

class AvailableSensor(
   private val context: Context
) {
    private lateinit var  sensorManager: SensorManager

    fun showALl(): List<Sensor> {
        sensorManager = context.getSystemService(Context.SENSOR_SERVICE) as SensorManager
        return sensorManager.getSensorList(Sensor.TYPE_ALL)

    }
    fun checkAvailableSensor(sensorType: Int): Boolean {
        sensorManager = context.getSystemService(Context.SENSOR_SERVICE) as SensorManager
        return sensorManager.getDefaultSensor(sensorType) != null

    }


}