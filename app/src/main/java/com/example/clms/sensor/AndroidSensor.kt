package com.example.clms.sensor

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager

/**
 * Lifecycle-safe Android [SensorManager] wrapper for hardware sensors.
 */
abstract class AndroidSensor(
    private val context: Context,
    sensorType: Int,
    private val sensorFeature: String
) : MeasurableSensor(sensorType), SensorEventListener {

    private var sensorManager: SensorManager? = null
    private var sensor: Sensor? = null

    override val doesSensorExist: Boolean
        get() = context.packageManager.hasSystemFeature(sensorFeature)

    override fun startListening() {
        if (!doesSensorExist) {
            return
        }
        if (sensorManager == null) {
            val manager = context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
            sensorManager = manager
            sensor = manager?.getDefaultSensor(sensorType)
        }
        val manager = sensorManager ?: return
        val targetSensor = sensor ?: return
        manager.registerListener(this, targetSensor, SensorManager.SENSOR_DELAY_NORMAL)
    }

    override fun stopListening() {
        if (!doesSensorExist) {
            return
        }
        sensorManager?.unregisterListener(this)
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit

    override fun onSensorChanged(event: SensorEvent?) {
        if (!doesSensorExist || event?.sensor?.type != sensorType) {
            return
        }
        onSensorValueChanged?.invoke(event.values.toList())
    }
}
