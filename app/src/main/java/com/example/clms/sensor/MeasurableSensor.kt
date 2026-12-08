package com.example.clms.sensor

/**
 * Base abstraction for Android hardware sensors emitting float value vectors.
 */
abstract class MeasurableSensor(
    protected val sensorType: Int
) {
    abstract val doesSensorExist: Boolean

    protected var onSensorValueChanged: ((List<Float>) -> Unit)? = null

    abstract fun startListening()

    abstract fun stopListening()

    fun setOnSensorValueChangedListener(listener: (List<Float>) -> Unit) {
        onSensorValueChanged = listener
    }

    @Deprecated(
        message = "Use setOnSensorValueChangedListener",
        replaceWith = ReplaceWith("setOnSensorValueChangedListener(listener)")
    )
    fun setonSensorValueChanged(listener: (List<Float>) -> Unit) {
        setOnSensorValueChangedListener(listener)
    }
}
