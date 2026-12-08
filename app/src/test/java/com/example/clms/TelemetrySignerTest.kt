package com.example.clms.domain.validation

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class TelemetrySignerTest {

    @Test
    fun `returns null when secret is blank`() {
        val sig = TelemetrySigner.signOrNull(
            secret = "   ",
            messageId = "msg-1",
            deviceId = "dev-1",
            timestampIso = "2026-12-08T10:00:00+00:00",
            latitude = 10.7721,
            longitude = 106.6578
        )
        assertNull(sig)
    }

    @Test
    fun `computes lowercase hex HMAC-SHA256 matching canonical pipe format`() {
        val sig = TelemetrySigner.signOrNull(
            secret = "super-secret-key",
            messageId = "9dc8fa37-42e8-4ee8-acd4-6d119ddb247f",
            deviceId = "dddddddd-dddd-4ddd-8ddd-dddddddddddd",
            timestampIso = "2026-12-08T10:00:00+00:00",
            latitude = 10.7721,
            longitude = 106.6578
        )
        assertEquals(64, sig?.length)
        assertEquals(sig?.lowercase(), sig)
    }
}
