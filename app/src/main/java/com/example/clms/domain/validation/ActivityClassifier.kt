package com.example.clms.domain.validation

import kotlin.math.abs
import kotlin.math.sqrt

/**
 * Classifies coarse child movement state from GPS speed and linear acceleration magnitude.
 */
object ActivityClassifier {
    private const val EARTH_GRAVITY = 9.80665f
    private const val ACCEL_MOTION_THRESHOLD = 1.2f
    private const val WALKING_SPEED_MPS = 0.7f
    private const val RUNNING_SPEED_MPS = 2.8f

    /**
     * Computes linear acceleration magnitude (`|sqrt(x^2 + y^2 + z^2) - g|`) in m/s^2.
     */
    fun computeLinearAcceleration(x: Float, y: Float, z: Float): Float {
        val total = sqrt(x * x + y * y + z * z)
        return abs(total - EARTH_GRAVITY)
    }

    /**
     * Returns one of `STILL`, `WALKING`, `RUNNING`, or `MOVING` for backend `deviceStatus.activity`.
     */
    fun classify(speedMps: Float?, linearAcceleration: Float): String {
        val speed = speedMps ?: 0f
        return when {
            speed >= RUNNING_SPEED_MPS -> "RUNNING"
            speed >= WALKING_SPEED_MPS -> "WALKING"
            linearAcceleration >= ACCEL_MOTION_THRESHOLD -> "MOVING"
            else -> "STILL"
        }
    }
}
