package com.example.clms.data.mqtt

import com.example.clms.domain.model.DeviceStatusPayload
import com.example.clms.domain.model.LocationPayload
import com.example.clms.domain.model.LocationSample
import com.example.clms.domain.model.NetworkStatus
import com.example.clms.domain.model.PairedDeviceSession
import com.example.clms.domain.model.SosPayload
import com.example.clms.domain.model.TelemetryPayload
import com.example.clms.domain.validation.TelemetrySigner
import com.example.clms.domain.validation.TelemetryValidator
import com.google.gson.Gson
import java.util.UUID

/**
 * Builds MQTT topics and backend-compliant camelCase JSON payloads for telemetry and SOS events.
 */
class MqttPayloadBuilder(
    private val gson: Gson = Gson()
) {
    fun telemetryTopic(deviceId: String): String = "clms/devices/$deviceId/telemetry"

    fun sosTopic(deviceId: String): String = "clms/devices/$deviceId/sos"

    fun buildTelemetryPayload(
        session: PairedDeviceSession,
        sample: LocationSample,
        batteryLevel: Int?,
        networkStatus: NetworkStatus,
        activity: String?,
        hmacSecret: String? = null,
        messageId: String = UUID.randomUUID().toString(),
        timestampEpochMs: Long = sample.timestampEpochMs
    ): TelemetryPayload {
        val timestampIso = TelemetryValidator.formatUtcIso(timestampEpochMs)
        val signature = TelemetrySigner.signOrNull(
            secret = hmacSecret,
            messageId = messageId,
            deviceId = session.deviceId,
            timestampIso = timestampIso,
            latitude = sample.latitude,
            longitude = sample.longitude
        )
        return TelemetryPayload(
            messageId = messageId,
            childId = session.childId,
            deviceId = session.deviceId,
            timestamp = timestampIso,
            location = LocationPayload(
                latitude = sample.latitude,
                longitude = sample.longitude,
                accuracyMeters = sample.accuracyMeters.toDouble(),
                altitudeMeters = sample.altitudeMeters,
                speedMps = sample.speedMps?.toDouble(),
                source = sample.source
            ),
            deviceStatus = DeviceStatusPayload(
                batteryLevel = batteryLevel,
                networkStatus = networkStatus,
                activity = activity
            ),
            deviceToken = session.deviceToken,
            signature = signature
        )
    }

    fun buildSosPayload(
        session: PairedDeviceSession,
        sample: LocationSample?,
        messageId: String = UUID.randomUUID().toString(),
        timestampEpochMs: Long = System.currentTimeMillis()
    ): SosPayload {
        val timestampIso = TelemetryValidator.formatUtcIso(timestampEpochMs)
        val locationPayload = sample?.let {
            LocationPayload(
                latitude = it.latitude,
                longitude = it.longitude,
                accuracyMeters = it.accuracyMeters.toDouble(),
                altitudeMeters = it.altitudeMeters,
                speedMps = it.speedMps?.toDouble(),
                source = it.source
            )
        }
        return SosPayload(
            messageId = messageId,
            childId = session.childId,
            deviceId = session.deviceId,
            timestamp = timestampIso,
            deviceToken = session.deviceToken,
            location = locationPayload
        )
    }

    fun toJson(payload: Any): String = gson.toJson(payload)
}
