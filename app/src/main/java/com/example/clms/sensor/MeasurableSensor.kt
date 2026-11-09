package com.example.clms.sensor

abstract class MeasurableSensor(
    protected val sensorType: Int
) {
    abstract val doesSensorExit: Boolean

    protected var onSensorValueChanged: ((List<Float>) -> Unit)? = null

    abstract fun startListening()
    abstract fun stopListening()

    fun setonSensorValueChanged(listener:(List<Float>) -> Unit) {
        onSensorValueChanged = listener
    }


}