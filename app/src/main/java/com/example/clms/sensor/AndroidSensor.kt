package com.example.clms.sensor

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager

abstract class AndroidSensor(
    private val context: Context,
    sensorType: Int,
    private val sensorFeature: String

): MeasurableSensor(sensorType), SensorEventListener {
    lateinit var sensorManager: SensorManager

    override val doesSensorExit: Boolean
        get() = context.packageManager.hasSystemFeature(sensorFeature)
    private var sensor: Sensor? = null
    override fun startListening() {
        if(!doesSensorExit) {
            return
        }
        if(!::sensorManager.isInitialized && sensor == null) {
            sensorManager = context.getSystemService(Context.SENSOR_SERVICE) as SensorManager
            sensor = sensorManager.getDefaultSensor(sensorType)
        }
        sensor?.let {
            sensorManager.registerListener(this, it, SensorManager.SENSOR_DELAY_NORMAL)
        }
    }

    override fun stopListening() {
        if(!doesSensorExit && !::sensorManager.isInitialized) {
            return
        }
        sensor?.let {
            sensorManager.unregisterListener(this)
        }

    }

    override fun onAccuracyChanged(p0: Sensor?, p1: Int) = Unit

    override fun onSensorChanged(p0: SensorEvent?) {
        if(!doesSensorExit) {
            return
        }
        if(p0?.sensor?.type == sensorType) {
            onSensorValueChanged?.invoke(p0.values.toList())
        }
    }
}