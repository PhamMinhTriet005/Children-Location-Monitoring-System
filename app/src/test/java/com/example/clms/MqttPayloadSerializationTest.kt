package com.example.clms.data.mqtt

import com.example.clms.domain.model.LocationSample
import com.example.clms.domain.model.LocationSource
import com.example.clms.domain.model.NetworkStatus
import com.example.clms.domain.model.PairedDeviceSession
import com.google.gson.JsonParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MqttPayloadSerializationTest {

    private val builder = MqttPayloadBuilder()
    private val sampleSession = PairedDeviceSession(
        parentId = "11111111-1111-4111-8111-111111111111",
        parentUsername = "maya.parent",
        parentFullName = "Maya Nguyen",
        childId = "aaaaaaaa-aaaa-4aaa-8aaa-aaaaaaaaaaaa",
        childFullName = "Avery Nguyen",
        deviceId = "dddddddd-dddd-4ddd-8ddd-dddddddddddd",
        deviceType = "PHONE",
        deviceToken = "secret-one-time-device-token-123456",
        deviceIdentifier = "clms-pixel-1234"
    )

    @Test
    fun `telemetry topic and JSON match backend camelCase contract`() {
        val sample = LocationSample(
            latitude = 10.7721,
            longitude = 106.6578,
            accuracyMeters = 5.0f,
            altitudeMeters = 12.5,
            speedMps = 1.2f,
            timestampEpochMs = 1_765_188_000_000L,
            source = LocationSource.FUSED
        )
        val payload = builder.buildTelemetryPayload(
            session = sampleSession,
            sample = sample,
            batteryLevel = 80,
            networkStatus = NetworkStatus.ONLINE,
            activity = "WALKING",
            hmacSecret = null,
            messageId = "9dc8fa37-42e8-4ee8-acd4-6d119ddb247f"
        )
        val json = builder.toJson(payload)
        val root = JsonParser.parseString(json).asJsonObject

        assertEquals(
            "clms/devices/dddddddd-dddd-4ddd-8ddd-dddddddddddd/telemetry",
            builder.telemetryTopic(sampleSession.deviceId)
        )
        assertEquals("9dc8fa37-42e8-4ee8-acd4-6d119ddb247f", root["messageId"].asString)
        assertEquals(sampleSession.childId, root["childId"].asString)
        assertEquals(sampleSession.deviceId, root["deviceId"].asString)
        assertEquals(sampleSession.deviceToken, root["deviceToken"].asString)
        assertTrue(root["timestamp"].asString.endsWith("+00:00"))

        // Ensure old PascalCase keys are completely gone
        assertFalse(root.has("ChildId"))
        assertFalse(root.has("DeviceId"))
        assertFalse(root.has("Time"))
        assertFalse(root.has("signature"))

        val location = root["location"].asJsonObject
        assertEquals(10.7721, location["latitude"].asDouble, 0.0001)
        assertEquals(106.6578, location["longitude"].asDouble, 0.0001)
        assertEquals(5.0, location["accuracyMeters"].asDouble, 0.01)
        assertEquals("FUSED", location["source"].asString)

        val status = root["deviceStatus"].asJsonObject
        assertEquals(80, status["batteryLevel"].asInt)
        assertEquals("ONLINE", status["networkStatus"].asString)
        assertEquals("WALKING", status["activity"].asString)
    }

    @Test
    fun `sos topic and JSON include deviceToken and optional location`() {
        val sample = LocationSample(
            latitude = 10.7721,
            longitude = 106.6578,
            accuracyMeters = 6.0f,
            altitudeMeters = null,
            speedMps = null,
            timestampEpochMs = 1_765_188_000_000L
        )
        val payload = builder.buildSosPayload(
            session = sampleSession,
            sample = sample,
            messageId = "sos-msg-0001",
            timestampEpochMs = 1_765_188_000_000L
        )
        val root = JsonParser.parseString(builder.toJson(payload)).asJsonObject

        assertEquals(
            "clms/devices/dddddddd-dddd-4ddd-8ddd-dddddddddddd/sos",
            builder.sosTopic(sampleSession.deviceId)
        )
        assertEquals("sos-msg-0001", root["messageId"].asString)
        assertEquals(sampleSession.deviceToken, root["deviceToken"].asString)
        assertEquals(10.7721, root["location"].asJsonObject["latitude"].asDouble, 0.0001)
    }
}
