package com.example.clms.domain.model

import com.example.clms.BuildConfig
import com.google.gson.annotations.SerializedName

/**
 * Supported location sources matching backend `LocationSource` enum.
 */
enum class LocationSource {
    GPS,
    NETWORK,
    FUSED
}

/**
 * Supported network statuses matching backend `NetworkStatus` enum.
 */
enum class NetworkStatus {
    ONLINE,
    DEGRADED,
    OFFLINE
}

/**
 * Raw location reading captured by Android FusedLocationProvider before/after validation.
 */
data class LocationSample(
    val latitude: Double,
    val longitude: Double,
    val accuracyMeters: Float,
    val altitudeMeters: Double?,
    val speedMps: Float?,
    val timestampEpochMs: Long,
    val source: LocationSource = LocationSource.FUSED
)

/**
 * Location object serialized inside telemetry and SOS payloads.
 */
data class LocationPayload(
    val latitude: Double,
    val longitude: Double,
    @SerializedName("accuracyMeters")
    val accuracyMeters: Double,
    @SerializedName("altitudeMeters")
    val altitudeMeters: Double? = null,
    @SerializedName("speedMps")
    val speedMps: Double? = null,
    val source: LocationSource = LocationSource.FUSED
)

/**
 * Device status object serialized inside telemetry payloads.
 */
data class DeviceStatusPayload(
    @SerializedName("batteryLevel")
    val batteryLevel: Int? = null,
    @SerializedName("networkStatus")
    val networkStatus: NetworkStatus = NetworkStatus.ONLINE,
    val activity: String? = null
)

/**
 * Telemetry packet matching backend `TelemetryRequest` schema for both MQTT and HTTP.
 */
data class TelemetryPayload(
    @SerializedName("messageId")
    val messageId: String,
    @SerializedName("childId")
    val childId: String,
    @SerializedName("deviceId")
    val deviceId: String,
    val timestamp: String,
    val location: LocationPayload,
    @SerializedName("deviceStatus")
    val deviceStatus: DeviceStatusPayload,
    @SerializedName("deviceToken")
    val deviceToken: String? = null,
    val signature: String? = null
)

/**
 * Emergency SOS packet matching backend `SosRequest` schema for both MQTT and HTTP.
 */
data class SosPayload(
    @SerializedName("messageId")
    val messageId: String,
    @SerializedName("childId")
    val childId: String,
    @SerializedName("deviceId")
    val deviceId: String,
    val timestamp: String,
    @SerializedName("deviceToken")
    val deviceToken: String? = null,
    val location: LocationPayload? = null
)

/**
 * Response from `POST /api/v1/realtime/telemetry`.
 */
data class IngestionResult(
    @SerializedName("messageId")
    val messageId: String,
    val accepted: Boolean,
    @SerializedName("validationStatus")
    val validationStatus: String,
    @SerializedName("alertsCreated")
    val alertsCreated: List<String>
)

/**
 * Latest location returned by `GET /api/v1/children/{childId}/locations/latest`.
 */
data class LatestLocation(
    @SerializedName("childId")
    val childId: String,
    @SerializedName("deviceId")
    val deviceId: String,
    val timestamp: String,
    val latitude: Double,
    val longitude: Double,
    @SerializedName("accuracyMeters")
    val accuracyMeters: Double,
    @SerializedName("batteryLevel")
    val batteryLevel: Int?,
    @SerializedName("networkStatus")
    val networkStatus: String?,
    val source: String
)

/**
 * Alert response returned by `POST /api/v1/realtime/sos`.
 */
data class AlertResult(
    @SerializedName("alertId")
    val alertId: String,
    @SerializedName("childId")
    val childId: String,
    @SerializedName("deviceId")
    val deviceId: String?,
    @SerializedName("alertType")
    val alertType: String,
    @SerializedName("alertStatus")
    val alertStatus: String,
    @SerializedName("occurredAt")
    val occurredAt: String
)

/**
 * Runtime backend & MQTT connection configuration.
 */
data class ConnectionConfig(
    val apiBaseUrl: String = BuildConfig.DEFAULT_API_BASE_URL,
    val mqttHost: String = BuildConfig.DEFAULT_MQTT_HOST,
    val mqttPort: Int = BuildConfig.DEFAULT_MQTT_PORT,
    val mqttTls: Boolean = BuildConfig.DEFAULT_MQTT_TLS,
    val mqttUsername: String = BuildConfig.DEFAULT_MQTT_USERNAME,
    val mqttPassword: String = BuildConfig.DEFAULT_MQTT_PASSWORD,
    val telemetryHmacSecret: String = "",
    val telemetryIntervalMs: Long = DEFAULT_TELEMETRY_INTERVAL_MS
) {
    companion object {
        const val DEFAULT_TELEMETRY_INTERVAL_MS = 3000L
        const val DEFAULT_HEARTBEAT_INTERVAL_MS = 5000L
    }
}

/**
 * Live state of the MQTT telemetry client.
 */
enum class MqttConnectionState {
    DISCONNECTED,
    CONNECTING,
    CONNECTED,
    ERROR
}

/**
 * Live tracking snapshot shared between `LocationTrackingService` and UI screens.
 */
data class TrackingSnapshot(
    val isTracking: Boolean = false,
    val mqttState: MqttConnectionState = MqttConnectionState.DISCONNECTED,
    val pairedDevice: PairedDeviceSession? = null,
    val latitude: Double? = null,
    val longitude: Double? = null,
    val accuracyMeters: Float? = null,
    val speedMps: Float? = null,
    val altitudeMeters: Double? = null,
    val locationSource: LocationSource = LocationSource.FUSED,
    val batteryLevel: Int? = null,
    val networkStatus: NetworkStatus = NetworkStatus.ONLINE,
    val activity: String = "STILL",
    val accelX: Float = 0f,
    val accelY: Float = 0f,
    val accelZ: Float = 0f,
    val linearAcceleration: Float = 0f,
    val packetsSent: Int = 0,
    val lastSentIso: String? = null,
    val statusMessage: String = "Idle",
    val lastSosStatus: String? = null
)
