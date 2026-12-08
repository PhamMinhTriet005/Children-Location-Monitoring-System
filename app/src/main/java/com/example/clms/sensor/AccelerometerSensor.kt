package com.example.clms.sensor

import android.content.Context
import android.content.pm.PackageManager
import android.hardware.Sensor

/**
 * Reads 3-axis hardware accelerometer values (`[x, y, z]` in m/s^2).
 */
class AccelerometerSensor(
    context: Context
) : AndroidSensor(
    context = context,
    sensorType = Sensor.TYPE_ACCELEROMETER,
    sensorFeature = PackageManager.FEATURE_SENSOR_ACCELEROMETER
)
