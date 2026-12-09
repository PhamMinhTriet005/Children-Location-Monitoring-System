package com.example.clms.data.local

import android.content.Context
import android.content.SharedPreferences
import android.os.Build
import com.example.clms.BuildConfig
import com.example.clms.domain.model.AuthTokenResult
import com.example.clms.domain.model.ConnectionConfig
import com.example.clms.domain.model.PairedDeviceSession
import com.example.clms.domain.model.ParentAccount
import com.google.gson.Gson
import java.util.UUID

/**
 * Persists parent auth sessions, Keystore-encrypted device tokens, installation identifiers,
 * and runtime backend/MQTT connection settings in private SharedPreferences.
 */
class SessionStore(
    context: Context,
    private val cipher: SecureTokenCipher = SecureTokenCipher(),
    private val gson: Gson = Gson()
) {
    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    /**
     * Returns a stable installation identifier for device registration, generating one on first use.
     */
    fun getOrCreateInstallationIdentifier(): String {
        val existing = prefs.getString(KEY_INSTALLATION_ID, null)
        if (!existing.isNullOrBlank()) {
            return existing
        }
        return regenerateInstallationIdentifier()
    }

    /**
     * Replaces the installation identifier (e.g. if backend reports `DEVICE_ALREADY_REGISTERED`).
     */
    fun regenerateInstallationIdentifier(): String {
        val sanitizedModel = (Build.MODEL ?: "android")
            .lowercase()
            .replace(Regex("[^a-z0-9]+"), "-")
            .trim('-')
            .ifEmpty { "android" }
        val newId = "clms-$sanitizedModel-${UUID.randomUUID().toString().take(8)}"
        prefs.edit().putString(KEY_INSTALLATION_ID, newId).apply()
        return newId
    }

    /**
     * Builds a clean default friendly name from device manufacturer and model.
     */
    fun defaultFriendlyDeviceName(): String {
        val manufacturer = (Build.MANUFACTURER ?: "").trim()
        val model = (Build.MODEL ?: "Android Phone").trim()
        if (manufacturer.isEmpty()) {
            return model.take(100)
        }
        val combined = if (model.lowercase().startsWith(manufacturer.lowercase())) {
            model
        } else {
            val titledMfg = manufacturer.replaceFirstChar { ch ->
                if (ch.isLowerCase()) ch.titlecase() else ch.toString()
            }
            "$titledMfg $model"
        }
        return combined.take(100)
    }

    /**
     * Returns the environment-aware default API URL (`10.0.2.2` on emulators, LAN IP on hardware).
     */
    fun defaultApiBaseUrl(): String {
        return if (isRunningOnEmulator()) {
            BuildConfig.DEFAULT_API_BASE_URL
        } else {
            BuildConfig.DEFAULT_LAN_API_BASE_URL
        }
    }

    /**
     * Stores the short-lived parent JWT and profile returned by `/api/v1/auth/login`.
     */
    fun saveParentSession(authResult: AuthTokenResult) {
        val expiresAtMs = System.currentTimeMillis() + (authResult.expiresIn * 1000L)
        prefs.edit()
            .putString(KEY_ACCESS_TOKEN_ENC, cipher.encrypt(authResult.accessToken))
            .putLong(KEY_TOKEN_EXPIRES_AT_MS, expiresAtMs)
            .putString(KEY_PARENT_JSON, gson.toJson(authResult.parent))
            .apply()
    }

    /**
     * Returns the stored parent access token if it has not expired (with a 15s safety buffer).
     */
    fun getValidAccessToken(): String? {
        val expiresAtMs = prefs.getLong(KEY_TOKEN_EXPIRES_AT_MS, 0L)
        if (System.currentTimeMillis() + EXPIRY_SKEW_MS >= expiresAtMs) {
            return null
        }
        return cipher.decrypt(prefs.getString(KEY_ACCESS_TOKEN_ENC, null))
    }

    /**
     * Returns the last authenticated parent account metadata, if available.
     */
    fun getParentAccount(): ParentAccount? {
        val json = prefs.getString(KEY_PARENT_JSON, null) ?: return null
        return runCatching { gson.fromJson(json, ParentAccount::class.java) }.getOrNull()
    }

    /**
     * Saves the paired child device binding and Keystore-encrypted one-time `deviceToken`.
     */
    fun savePairedDevice(session: PairedDeviceSession) {
        prefs.edit()
            .putString(KEY_PAIRED_PARENT_ID, session.parentId)
            .putString(KEY_PAIRED_PARENT_USERNAME, session.parentUsername)
            .putString(KEY_PAIRED_PARENT_FULL_NAME, session.parentFullName)
            .putString(KEY_PAIRED_CHILD_ID, session.childId)
            .putString(KEY_PAIRED_CHILD_NAME, session.childFullName)
            .putString(KEY_PAIRED_DEVICE_ID, session.deviceId)
            .putString(KEY_PAIRED_DEVICE_TYPE, session.deviceType)
            .putString(
                KEY_PAIRED_DEVICE_NAME,
                session.deviceName.ifBlank { defaultFriendlyDeviceName() }
            )
            .putString(KEY_PAIRED_DEVICE_TOKEN_ENC, cipher.encrypt(session.deviceToken))
            .putString(KEY_PAIRED_DEVICE_IDENTIFIER, session.deviceIdentifier)
            .apply()
    }

    /**
     * Updates child linkage and friendly device name after Parent Web changes while retaining token.
     */
    fun updatePairedMetadata(childId: String, childFullName: String, deviceName: String?) {
        val current = getPairedDevice() ?: return
        savePairedDevice(
            current.copy(
                childId = childId,
                childFullName = childFullName,
                deviceName = deviceName?.takeIf { it.isNotBlank() } ?: current.deviceName
            )
        )
    }

    /**
     * Returns the paired child device session only if all required child & device fields exist.
     */
    fun getPairedDevice(): PairedDeviceSession? {
        val parentId = prefs.getString(KEY_PAIRED_PARENT_ID, "").orEmpty()
        val deviceId = prefs.getString(KEY_PAIRED_DEVICE_ID, null) ?: return null
        val childId = prefs.getString(KEY_PAIRED_CHILD_ID, null) ?: return null
        val childFullName = prefs.getString(KEY_PAIRED_CHILD_NAME, null) ?: return null
        val deviceToken =
            cipher.decrypt(prefs.getString(KEY_PAIRED_DEVICE_TOKEN_ENC, null)) ?: return null
        val deviceType = prefs.getString(KEY_PAIRED_DEVICE_TYPE, "SMARTPHONE").orEmpty()
        val deviceName = prefs.getString(KEY_PAIRED_DEVICE_NAME, null)
            ?.takeIf { it.isNotBlank() }
            ?: defaultFriendlyDeviceName()
        val deviceIdentifier = prefs.getString(KEY_PAIRED_DEVICE_IDENTIFIER, "")
            ?.takeIf { it.isNotBlank() }
            ?: getOrCreateInstallationIdentifier()

        val session = PairedDeviceSession(
            parentId = parentId,
            parentUsername = prefs.getString(KEY_PAIRED_PARENT_USERNAME, "").orEmpty(),
            parentFullName = prefs.getString(KEY_PAIRED_PARENT_FULL_NAME, "").orEmpty(),
            childId = childId,
            childFullName = childFullName,
            deviceId = deviceId,
            deviceType = deviceType,
            deviceName = deviceName,
            deviceToken = deviceToken,
            deviceIdentifier = deviceIdentifier
        )
        return if (session.isComplete()) session else null
    }

    /**
     * Clears only the paired device credentials while preserving connection settings.
     */
    fun clearPairedDevice() {
        prefs.edit()
            .remove(KEY_PAIRED_PARENT_ID)
            .remove(KEY_PAIRED_PARENT_USERNAME)
            .remove(KEY_PAIRED_PARENT_FULL_NAME)
            .remove(KEY_PAIRED_CHILD_ID)
            .remove(KEY_PAIRED_CHILD_NAME)
            .remove(KEY_PAIRED_DEVICE_ID)
            .remove(KEY_PAIRED_DEVICE_TYPE)
            .remove(KEY_PAIRED_DEVICE_NAME)
            .remove(KEY_PAIRED_DEVICE_TOKEN_ENC)
            .remove(KEY_PAIRED_DEVICE_IDENTIFIER)
            .apply()
    }

    /**
     * Clears both parent auth session and paired device credentials (used on Sign Out / Unpair).
     */
    fun clearAllAuthAndPairing() {
        prefs.edit()
            .remove(KEY_ACCESS_TOKEN_ENC)
            .remove(KEY_TOKEN_EXPIRES_AT_MS)
            .remove(KEY_PARENT_JSON)
            .apply()
        clearPairedDevice()
    }

    /**
     * Returns the active [ConnectionConfig], falling back to smart emulator/LAN defaults.
     */
    fun getConnectionConfig(): ConnectionConfig {
        val hasCustomPassword = prefs.contains(KEY_MQTT_PASSWORD_ENC)
        val mqttPassword = if (hasCustomPassword) {
            cipher.decrypt(prefs.getString(KEY_MQTT_PASSWORD_ENC, null)).orEmpty()
        } else {
            BuildConfig.DEFAULT_MQTT_PASSWORD
        }
        val hmacSecret = cipher.decrypt(prefs.getString(KEY_HMAC_SECRET_ENC, null)).orEmpty()
        return ConnectionConfig(
            apiBaseUrl = prefs.getString(KEY_API_BASE_URL, null)
                ?.takeIf { it.isNotBlank() }
                ?: defaultApiBaseUrl(),
            mqttHost = prefs.getString(KEY_MQTT_HOST, null)
                ?.takeIf { it.isNotBlank() }
                ?: BuildConfig.DEFAULT_MQTT_HOST,
            mqttPort = prefs.getInt(KEY_MQTT_PORT, BuildConfig.DEFAULT_MQTT_PORT),
            mqttTls = if (prefs.contains(KEY_MQTT_TLS)) {
                prefs.getBoolean(KEY_MQTT_TLS, BuildConfig.DEFAULT_MQTT_TLS)
            } else {
                BuildConfig.DEFAULT_MQTT_TLS
            },
            mqttUsername = prefs.getString(KEY_MQTT_USERNAME, null)
                ?: BuildConfig.DEFAULT_MQTT_USERNAME,
            mqttPassword = mqttPassword,
            telemetryHmacSecret = hmacSecret,
            telemetryIntervalMs = prefs.getLong(
                KEY_TELEMETRY_INTERVAL_MS,
                ConnectionConfig.DEFAULT_TELEMETRY_INTERVAL_MS
            )
        )
    }

    /**
     * Saves user-configured backend and MQTT connection settings.
     */
    fun saveConnectionConfig(config: ConnectionConfig) {
        val normalizedApiUrl = config.apiBaseUrl.trim().trimEnd('/').ifEmpty { defaultApiBaseUrl() }
        prefs.edit()
            .putString(KEY_API_BASE_URL, normalizedApiUrl)
            .putString(KEY_MQTT_HOST, config.mqttHost.trim())
            .putInt(KEY_MQTT_PORT, config.mqttPort)
            .putBoolean(KEY_MQTT_TLS, config.mqttTls)
            .putString(KEY_MQTT_USERNAME, config.mqttUsername.trim())
            .putString(KEY_MQTT_PASSWORD_ENC, cipher.encrypt(config.mqttPassword))
            .putString(KEY_HMAC_SECRET_ENC, cipher.encrypt(config.telemetryHmacSecret))
            .putLong(KEY_TELEMETRY_INTERVAL_MS, config.telemetryIntervalMs)
            .apply()
    }

    private fun isRunningOnEmulator(): Boolean {
        return Build.FINGERPRINT.startsWith("generic") ||
            Build.FINGERPRINT.startsWith("unknown") ||
            Build.MODEL.contains("google_sdk", ignoreCase = true) ||
            Build.MODEL.contains("Emulator", ignoreCase = true) ||
            Build.MODEL.contains("Android SDK built for", ignoreCase = true) ||
            Build.MANUFACTURER.contains("Genymotion", ignoreCase = true) ||
            (Build.BRAND.startsWith("generic") && Build.DEVICE.startsWith("generic")) ||
            Build.PRODUCT == "google_sdk" ||
            Build.HARDWARE.contains("goldfish", ignoreCase = true) ||
            Build.HARDWARE.contains("ranchu", ignoreCase = true)
    }

    companion object {
        private const val PREFS_NAME = "clms_secure_session"
        private const val EXPIRY_SKEW_MS = 15_000L

        private const val KEY_INSTALLATION_ID = "installation_id"
        private const val KEY_ACCESS_TOKEN_ENC = "access_token_enc"
        private const val KEY_TOKEN_EXPIRES_AT_MS = "token_expires_at_ms"
        private const val KEY_PARENT_JSON = "parent_json"

        private const val KEY_PAIRED_PARENT_ID = "paired_parent_id"
        private const val KEY_PAIRED_PARENT_USERNAME = "paired_parent_username"
        private const val KEY_PAIRED_PARENT_FULL_NAME = "paired_parent_full_name"
        private const val KEY_PAIRED_CHILD_ID = "paired_child_id"
        private const val KEY_PAIRED_CHILD_NAME = "paired_child_name"
        private const val KEY_PAIRED_DEVICE_ID = "paired_device_id"
        private const val KEY_PAIRED_DEVICE_TYPE = "paired_device_type"
        private const val KEY_PAIRED_DEVICE_NAME = "paired_device_name"
        private const val KEY_PAIRED_DEVICE_TOKEN_ENC = "paired_device_token_enc"
        private const val KEY_PAIRED_DEVICE_IDENTIFIER = "paired_device_identifier"

        private const val KEY_API_BASE_URL = "api_base_url"
        private const val KEY_MQTT_HOST = "mqtt_host"
        private const val KEY_MQTT_PORT = "mqtt_port"
        private const val KEY_MQTT_TLS = "mqtt_tls"
        private const val KEY_MQTT_USERNAME = "mqtt_username"
        private const val KEY_MQTT_PASSWORD_ENC = "mqtt_password_enc"
        private const val KEY_HMAC_SECRET_ENC = "hmac_secret_enc"
        private const val KEY_TELEMETRY_INTERVAL_MS = "telemetry_interval_ms"
    }
}
