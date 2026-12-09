package com.example.clms.data.remote

import com.example.clms.domain.model.ClmsApiException
import com.example.clms.domain.model.CreateChildRequest
import com.example.clms.domain.model.DeviceRegisterRequest
import com.example.clms.domain.model.DeviceStatusPayload
import com.example.clms.domain.model.LocationPayload
import com.example.clms.domain.model.LocationSource
import com.example.clms.domain.model.NetworkStatus
import com.example.clms.domain.model.PairedDeviceSession
import com.example.clms.domain.model.SosPayload
import com.example.clms.domain.model.TelemetryPayload
import kotlinx.coroutines.test.runTest
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class ClmsApiClientTest {

    private lateinit var server: MockWebServer
    private lateinit var client: ClmsApiClient

    @Before
    fun setUp() {
        server = MockWebServer()
        server.start()
        client = ClmsApiClient(baseUrlProvider = { server.url("/").toString().trimEnd('/') })
    }

    @After
    fun tearDown() {
        server.shutdown()
    }

    @Test
    fun `login parses parent token response`() = runTest {
        server.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setBody(
                    """
                    {
                      "data": {
                        "accessToken": "jwt-token-123",
                        "tokenType": "bearer",
                        "expiresIn": 900,
                        "parent": {
                          "parentId": "p-1",
                          "username": "maya.parent",
                          "email": "maya@example.test",
                          "fullName": "Maya Nguyen",
                          "phoneNumber": null,
                          "accountStatus": "ACTIVE",
                          "createdAt": "2026-12-08T10:00:00Z"
                        }
                      }
                    }
                    """.trimIndent()
                )
        )

        val result = client.login("maya.parent", "secret123")
        assertTrue(result.isSuccess)
        val data = result.getOrThrow()
        assertEquals("jwt-token-123", data.accessToken)
        assertEquals("Maya Nguyen", data.parent.fullName)

        val recorded = server.takeRequest()
        assertEquals("/api/v1/auth/login", recorded.path)
        assertEquals("POST", recorded.method)
    }

    @Test
    fun `registerDevice sends bearer token and parses one-time deviceToken`() = runTest {
        server.enqueue(
            MockResponse()
                .setResponseCode(201)
                .setBody(
                    """
                    {
                      "data": {
                        "device": {
                          "deviceId": "dev-uuid-1",
                          "childId": "child-uuid-1",
                          "deviceType": "PHONE",
                          "deviceStatus": "ACTIVE",
                          "registeredAt": "2026-12-08T10:00:00Z",
                          "lastSeenAt": null
                        },
                        "deviceToken": "one-time-token-abc"
                      }
                    }
                    """.trimIndent()
                )
        )

        val result = client.registerDevice(
            accessToken = "bearer-jwt",
            childId = "child-uuid-1",
            request = DeviceRegisterRequest(
                deviceType = "SMARTPHONE",
                deviceName = "Pixel 8",
                identifier = "clms-pixel-1"
            )
        )
        assertTrue(result.isSuccess)
        assertEquals("dev-uuid-1", result.getOrThrow().device.deviceId)
        assertEquals("one-time-token-abc", result.getOrThrow().deviceToken)

        val recorded = server.takeRequest()
        assertEquals("Bearer bearer-jwt", recorded.getHeader("Authorization"))
        assertEquals("/api/v1/children/child-uuid-1/devices", recorded.path)
        assertTrue(recorded.body.readUtf8().contains("\"deviceName\":\"Pixel 8\""))
    }

    @Test
    fun `listAllDevices and revokeDeviceById match upgraded backend endpoints`() = runTest {
        server.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setBody(
                    """
                    {
                      "data": [
                        {
                          "deviceId": "dev-1",
                          "childId": "child-1",
                          "childName": "Minh An",
                          "deviceType": "SMARTPHONE",
                          "deviceName": "An Phone",
                          "deviceStatus": "ACTIVE",
                          "registeredAt": "2026-12-09T10:00:00Z",
                          "lastSeenAt": null
                        },
                        {
                          "deviceId": "dev-2",
                          "childId": null,
                          "childName": null,
                          "deviceType": "SMARTWATCH",
                          "deviceName": null,
                          "deviceStatus": "ACTIVE",
                          "registeredAt": "2026-12-09T10:05:00Z",
                          "lastSeenAt": null
                        }
                      ]
                    }
                    """.trimIndent()
                )
        )
        server.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setBody("""{"data":{"message":"Device revoked"}}""")
        )

        val devices = client.listAllDevices("bearer-jwt").getOrThrow()
        assertEquals(2, devices.size)
        assertEquals("Minh An", devices[0].childName)
        assertEquals("An Phone", devices[0].deviceName)
        assertEquals(null, devices[1].childId)
        assertEquals("/api/v1/devices", server.takeRequest().path)

        val revoked = client.revokeDeviceById("bearer-jwt", "dev-1").getOrThrow()
        assertEquals("Device revoked", revoked["message"])
        val delRequest = server.takeRequest()
        assertEquals("DELETE", delRequest.method)
        assertEquals("/api/v1/devices/dev-1", delRequest.path)
    }

    @Test
    fun `paired device session requires complete child and device info`() {
        val incomplete = PairedDeviceSession(
            parentId = "p-1",
            parentUsername = "parent",
            parentFullName = "Parent One",
            childId = "",
            childFullName = "Minh An",
            deviceId = "d-1",
            deviceType = "SMARTPHONE",
            deviceName = "Pixel 8",
            deviceToken = "token-123",
            deviceIdentifier = "id-1"
        )
        assertEquals(false, incomplete.isComplete())

        val missingDeviceName = incomplete.copy(childId = "c-1", deviceName = "")
        assertEquals(false, missingDeviceName.isComplete())

        val complete = incomplete.copy(childId = "c-1")
        assertTrue(complete.isComplete())
    }

    @Test
    fun `maps structured backend ApiError into ClmsApiException`() = runTest {
        server.enqueue(
            MockResponse()
                .setResponseCode(409)
                .setBody(
                    """
                    {
                      "error": {
                        "code": "DEVICE_ALREADY_REGISTERED",
                        "message": "The device identifier is already registered",
                        "details": null
                      },
                      "traceId": "trace-1"
                    }
                    """.trimIndent()
                )
        )

        val result = client.createChild("jwt", CreateChildRequest(fullName = "Avery"))
        assertTrue(result.isFailure)
        val error = result.exceptionOrNull() as ClmsApiException
        assertEquals(409, error.httpStatus)
        assertEquals("DEVICE_ALREADY_REGISTERED", error.errorCode)
    }

    @Test
    fun `telemetry and sos HTTP fallbacks send X-Device-Token header`() = runTest {
        server.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setBody(
                    """
                    {"data":{"messageId":"msg-0001","accepted":true,"validationStatus":"VALID","alertsCreated":[]}}
                    """.trimIndent()
                )
        )
        server.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setBody(
                    """
                    {"data":{"alertId":"alert-1","childId":"c1","deviceId":"d1","alertType":"SOS","alertStatus":"OPEN","occurredAt":"2026-12-08T10:00:00Z"}}
                    """.trimIndent()
                )
        )

        val telemetryRes = client.sendTelemetryHttp(
            TelemetryPayload(
                messageId = "msg-0001",
                childId = "c1",
                deviceId = "d1",
                timestamp = "2026-12-08T10:00:00+00:00",
                location = LocationPayload(10.7721, 106.6578, 5.0, source = LocationSource.FUSED),
                deviceStatus = DeviceStatusPayload(85, NetworkStatus.ONLINE, "STILL")
            ),
            deviceToken = "secret-device-token"
        )
        assertTrue(telemetryRes.isSuccess)
        assertEquals("secret-device-token", server.takeRequest().getHeader("X-Device-Token"))

        val sosRes = client.sendSosHttp(
            SosPayload(
                messageId = "sos-0001",
                childId = "c1",
                deviceId = "d1",
                timestamp = "2026-12-08T10:00:00+00:00",
                location = LocationPayload(10.7721, 106.6578, 5.0)
            ),
            deviceToken = "secret-device-token"
        )
        assertTrue(sosRes.isSuccess)
        assertEquals("SOS", sosRes.getOrThrow().alertType)
        assertEquals("secret-device-token", server.takeRequest().getHeader("X-Device-Token"))
    }
}
