package com.example.clms.domain.validation

import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec

/**
 * Computes optional HMAC-SHA256 telemetry signatures matching the backend canonical format:
 * `messageId|deviceId|timestamp|latitude|longitude`.
 */
object TelemetrySigner {
    private const val HMAC_SHA256 = "HmacSHA256"

    /**
     * Returns a 64-character lowercase hex HMAC-SHA256 signature, or null if [secret] is blank.
     */
    fun signOrNull(
        secret: String?,
        messageId: String,
        deviceId: String,
        timestampIso: String,
        latitude: Double,
        longitude: Double
    ): String? {
        val trimmedSecret = secret?.trim().orEmpty()
        if (trimmedSecret.isEmpty()) {
            return null
        }
        val canonical = listOf(
            messageId,
            deviceId,
            timestampIso,
            latitude.toString(),
            longitude.toString()
        ).joinToString(separator = "|")

        val mac = Mac.getInstance(HMAC_SHA256)
        mac.init(SecretKeySpec(trimmedSecret.toByteArray(Charsets.UTF_8), HMAC_SHA256))
        val digest = mac.doFinal(canonical.toByteArray(Charsets.UTF_8))
        return digest.joinToString(separator = "") { "%02x".format(it) }
    }
}
