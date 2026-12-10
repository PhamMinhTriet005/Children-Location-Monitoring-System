package com.example.clms.domain.validation

import com.example.clms.domain.model.LocationSample
import com.example.clms.domain.model.LocationSource
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TelemetryValidatorTest {

    private val validator = TelemetryValidator()
    private val nowMs = 1_700_000_000_000L

    @Test
    fun `accepts valid GPS sample within all bounds`() {
        val sample = LocationSample(
            latitude = 10.7721,
            longitude = 106.6578,
            accuracyMeters = 8.5f,
            altitudeMeters = 12.0,
            speedMps = 1.5f,
            timestampEpochMs = nowMs - 2_000L,
            source = LocationSource.FUSED
        )

        val result = validator.validate(sample, previousSample = null, nowEpochMs = nowMs)
        assertTrue(result is TelemetryValidator.Result.Valid)
    }

    @Test
    fun `rejects sample with accuracy greater than 100 meters`() {
        val sample = LocationSample(
            latitude = 10.7721,
            longitude = 106.6578,
            accuracyMeters = 150f,
            altitudeMeters = null,
            speedMps = 0f,
            timestampEpochMs = nowMs
        )

        val result = validator.validate(sample, nowEpochMs = nowMs)
        assertTrue(result is TelemetryValidator.Result.Rejected)
    }

    @Test
    fun `rejects stale location older than max age`() {
        val sample = LocationSample(
            latitude = 10.7721,
            longitude = 106.6578,
            accuracyMeters = 5f,
            altitudeMeters = null,
            speedMps = 0f,
            timestampEpochMs = nowMs - 150_000L
        )

        val result = validator.validate(sample, nowEpochMs = nowMs)
        assertTrue(result is TelemetryValidator.Result.Rejected)
    }

    @Test
    fun `rejects out of order sample older than previous`() {
        val prev = LocationSample(
            latitude = 10.7721,
            longitude = 106.6578,
            accuracyMeters = 5f,
            altitudeMeters = null,
            speedMps = 0f,
            timestampEpochMs = nowMs - 5_000L
        )
        val older = prev.copy(timestampEpochMs = nowMs - 10_000L)

        val result = validator.validate(older, previousSample = prev, nowEpochMs = nowMs)
        assertTrue(result is TelemetryValidator.Result.Rejected)
    }

    @Test
    fun `rejects implausible GPS jump exceeding 70 meters per second`() {
        val prev = LocationSample(
            latitude = 10.7721,
            longitude = 106.6578,
            accuracyMeters = 5f,
            altitudeMeters = null,
            speedMps = 1f,
            timestampEpochMs = nowMs - 2_000L
        )
        val jumped = prev.copy(
            latitude = 10.8721, // ~11 km north in 2 seconds
            timestampEpochMs = nowMs
        )

        val result = validator.validate(jumped, previousSample = prev, nowEpochMs = nowMs)
        assertTrue(result is TelemetryValidator.Result.Rejected)
    }

    @Test
    fun `formats UTC ISO timestamp with +00_00 offset`() {
        val iso = TelemetryValidator.formatUtcIso(1_765_188_000_000L)
        assertTrue(iso.endsWith("+00:00"))
        assertEquals(25, iso.length)
    }
}
