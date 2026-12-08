package com.example.clms.service

import com.example.clms.domain.model.MqttConnectionState
import com.example.clms.domain.model.NetworkStatus
import com.example.clms.domain.model.PairedDeviceSession
import com.example.clms.domain.model.TrackingSnapshot
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/**
 * Process-wide reactive holder for the active child tracking state consumed by Activities.
 */
object TrackingRepository {
    private val _snapshot = MutableStateFlow(TrackingSnapshot())
    val snapshot: StateFlow<TrackingSnapshot> = _snapshot.asStateFlow()

    fun updatePairedDevice(session: PairedDeviceSession?) {
        _snapshot.update { it.copy(pairedDevice = session) }
    }

    fun updateTrackingState(isTracking: Boolean, statusMessage: String) {
        _snapshot.update { it.copy(isTracking = isTracking, statusMessage = statusMessage) }
    }

    fun updateMqttState(mqttState: MqttConnectionState) {
        _snapshot.update { it.copy(mqttState = mqttState) }
    }

    fun updateBattery(level: Int) {
        _snapshot.update { it.copy(batteryLevel = level) }
    }

    fun updateNetwork(status: NetworkStatus) {
        _snapshot.update { it.copy(networkStatus = status) }
    }

    fun updateAccelerometer(x: Float, y: Float, z: Float, linear: Float, activity: String) {
        _snapshot.update {
            it.copy(
                accelX = x,
                accelY = y,
                accelZ = z,
                linearAcceleration = linear,
                activity = activity
            )
        }
    }

    fun updateLocation(
        latitude: Double,
        longitude: Double,
        accuracyMeters: Float,
        speedMps: Float?,
        altitudeMeters: Double?,
        activity: String
    ) {
        _snapshot.update {
            it.copy(
                latitude = latitude,
                longitude = longitude,
                accuracyMeters = accuracyMeters,
                speedMps = speedMps,
                altitudeMeters = altitudeMeters,
                activity = activity
            )
        }
    }

    fun recordPacketSent(sentIso: String, transport: String) {
        _snapshot.update {
            it.copy(
                packetsSent = it.packetsSent + 1,
                lastSentIso = sentIso,
                statusMessage = "Streaming via $transport"
            )
        }
    }

    fun updateStatusMessage(message: String) {
        _snapshot.update { it.copy(statusMessage = message) }
    }

    fun updateSosStatus(status: String) {
        _snapshot.update { it.copy(lastSosStatus = status) }
    }

    fun resetSessionMetrics() {
        _snapshot.value = TrackingSnapshot()
    }
}
