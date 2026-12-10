package com.example.clms.domain.model

import com.google.gson.annotations.SerializedName

/**
 * Request body for registering a tracking device (`POST /api/v1/children/{childId}/devices`).
 */
data class DeviceRegisterRequest(
    @SerializedName("deviceType")
    val deviceType: String = "SMARTPHONE",
    @SerializedName("deviceName")
    val deviceName: String? = null,
    val identifier: String
)

/**
 * Tracking device metadata returned by the CLMS backend (`V3`/`V4`).
 */
data class TrackingDevice(
    @SerializedName("deviceId")
    val deviceId: String,
    @SerializedName("childId")
    val childId: String? = null,
    @SerializedName("childName")
    val childName: String? = null,
    @SerializedName("deviceType")
    val deviceType: String,
    @SerializedName("deviceName")
    val deviceName: String? = null,
    @SerializedName("deviceStatus")
    val deviceStatus: String,
    @SerializedName("registeredAt")
    val registeredAt: String,
    @SerializedName("lastSeenAt")
    val lastSeenAt: String? = null
)

/**
 * Registration response containing the one-time `deviceToken` returned at creation.
 */
data class DeviceRegistrationResult(
    val device: TrackingDevice,
    @SerializedName("deviceToken")
    val deviceToken: String
)

/**
 * Locally persisted pairing session binding this Android device to a child and parent account.
 */
data class PairedDeviceSession(
    val parentId: String,
    val parentUsername: String,
    val parentFullName: String,
    val childId: String,
    val childFullName: String,
    val deviceId: String,
    val deviceType: String,
    val deviceName: String = "",
    val deviceToken: String,
    val deviceIdentifier: String
) {
    /**
     * Returns true only when every required parent, child, and device registration field is set.
     */
    fun isComplete(): Boolean {
        return parentId.isNotBlank() &&
            childId.isNotBlank() &&
            childFullName.isNotBlank() &&
            deviceId.isNotBlank() &&
            deviceType.isNotBlank() &&
            deviceName.isNotBlank() &&
            deviceToken.isNotBlank() &&
            deviceIdentifier.isNotBlank()
    }
}

/**
 * Combined UI model for displaying a tracked child device in Dashboard and Device screens.
 */
data class ChildDeviceOverview(
    val childId: String,
    val childName: String,
    val deviceId: String,
    val deviceType: String,
    val deviceName: String? = null,
    val deviceStatus: String,
    val isLocalDevice: Boolean,
    val batteryLevel: Int? = null,
    val latitude: Double? = null,
    val longitude: Double? = null,
    val lastSeenAt: String? = null
)
