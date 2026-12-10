package com.example.clms.domain.validation

import com.example.clms.domain.model.LocationSample
import java.time.Instant
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Validates raw GPS/fused samples against the CLMS backend ingestion constraints before
 * publishing over MQTT or HTTP.
 */
class TelemetryValidator(
    private val maxAccuracyMeters: Float = DEFAULT_MAX_ACCURACY_METERS,
    private val maxSpeedMps: Float = DEFAULT_MAX_SPEED_MPS,
    private val maxAgeSeconds: Long = DEFAULT_MAX_AGE_SECONDS,
    private val futureSkewSeconds: Long = DEFAULT_FUTURE_SKEW_SECONDS
) {
    sealed class Result {
        data class Valid(val normalizedSample: LocationSample) : Result()
        data class Rejected(val reason: String) : Result()
    }

    /**
     * Validates [sample] against coordinate bounds, accuracy, speed, timestamp freshness,
     * monotonic ordering, and Haversine jump limits relative to [previousSample].
     */
    fun validate(
        sample: LocationSample,
        previousSample: LocationSample? = null,
        nowEpochMs: Long = System.currentTimeMillis()
    ): Result {
        if (sample.latitude !in -90.0..90.0 || sample.longitude !in -180.0..180.0) {
            return Result.Rejected("Coordinates out of range")
        }
        if (sample.accuracyMeters <= 0f || sample.accuracyMeters > maxAccuracyMeters) {
            return Result.Rejected(
                "GPS accuracy %.1fm exceeds %.0fm limit".format(
                    sample.accuracyMeters,
                    maxAccuracyMeters
                )
            )
        }
        val safeSpeed = sample.speedMps?.takeIf { it >= 0f }
        if (safeSpeed != null && safeSpeed > maxSpeedMps) {
            return Result.Rejected("Reported speed %.1f m/s is implausible".format(safeSpeed))
        }

        val ageMs = nowEpochMs - sample.timestampEpochMs
        if (ageMs > maxAgeSeconds * 1000L) {
            return Result.Rejected("Location fix is stale (${ageMs / 1000L}s old)")
        }
        if (sample.timestampEpochMs - nowEpochMs > futureSkewSeconds * 1000L) {
            return Result.Rejected("Location timestamp is too far in the future")
        }

        val effectiveTimestampMs = if (previousSample != null &&
            sample.timestampEpochMs < previousSample.timestampEpochMs
        ) {
            return Result.Rejected("Out-of-order location timestamp")
        } else {
            sample.timestampEpochMs
        }

        if (previousSample != null && effectiveTimestampMs > previousSample.timestampEpochMs) {
            val elapsedSeconds =
                (effectiveTimestampMs - previousSample.timestampEpochMs) / 1000.0
            if (elapsedSeconds > 0.0) {
                val distanceMeters = haversineDistanceMeters(
                    previousSample.latitude,
                    previousSample.longitude,
                    sample.latitude,
                    sample.longitude
                )
                if (distanceMeters / elapsedSeconds > maxSpeedMps) {
                    return Result.Rejected(
                        "GPS jump detected (%.0fm in %.1fs)".format(distanceMeters, elapsedSeconds)
                    )
                }
            }
        }

        return Result.Valid(sample.copy(speedMps = safeSpeed))
    }

    companion object {
        const val DEFAULT_MAX_ACCURACY_METERS = 100f
        const val DEFAULT_MAX_SPEED_MPS = 70f
        const val DEFAULT_MAX_AGE_SECONDS = 110L
        const val DEFAULT_FUTURE_SKEW_SECONDS = 20L
        private const val EARTH_RADIUS_METERS = 6_371_000.0

        private val UTC_FORMATTER: DateTimeFormatter =
            DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss'+00:00'")
                .withZone(ZoneOffset.UTC)

        /**
         * Formats an epoch millisecond timestamp as UTC ISO-8601 (`+00:00`) matching Python's
         * `datetime.isoformat()` output.
         */
        fun formatUtcIso(epochMs: Long): String {
            return UTC_FORMATTER.format(Instant.ofEpochMilli(epochMs).truncatedTo(ChronoUnit.SECONDS))
        }

        /**
         * Computes the great-circle distance in meters between two WGS-84 coordinates.
         */
        fun haversineDistanceMeters(
            lat1: Double,
            lon1: Double,
            lat2: Double,
            lon2: Double
        ): Double {
            val dLat = Math.toRadians(lat2 - lat1)
            val dLon = Math.toRadians(lon2 - lon1)
            val radLat1 = Math.toRadians(lat1)
            val radLat2 = Math.toRadians(lat2)
            val a = sin(dLat / 2).pow(2) +
                cos(radLat1) * cos(radLat2) * sin(dLon / 2).pow(2)
            val c = 2 * atan2(sqrt(a), sqrt(1 - a))
            return EARTH_RADIUS_METERS * c
        }
    }
}
