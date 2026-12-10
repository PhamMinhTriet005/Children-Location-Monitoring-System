package com.example.clms.domain.model

import com.google.gson.annotations.SerializedName

/**
 * Request body for parent login (`POST /api/v1/auth/login`).
 */
data class LoginRequest(
    val username: String,
    val password: String
)

/**
 * Request body for parent registration (`POST /api/v1/auth/register`).
 */
data class RegisterRequest(
    val username: String,
    val password: String,
    val email: String? = null,
    @SerializedName("fullName")
    val fullName: String,
    @SerializedName("phoneNumber")
    val phoneNumber: String? = null
)

/**
 * Parent account details returned by the backend.
 */
data class ParentAccount(
    @SerializedName("parentId")
    val parentId: String,
    val username: String,
    val email: String?,
    @SerializedName("fullName")
    val fullName: String,
    @SerializedName("phoneNumber")
    val phoneNumber: String?,
    @SerializedName("accountStatus")
    val accountStatus: String,
    @SerializedName("createdAt")
    val createdAt: String
)

/**
 * Authenticated parent token response (`POST /api/v1/auth/login`).
 */
data class AuthTokenResult(
    @SerializedName("accessToken")
    val accessToken: String,
    @SerializedName("tokenType")
    val tokenType: String,
    @SerializedName("expiresIn")
    val expiresIn: Long,
    val parent: ParentAccount
)

/**
 * Readiness status returned by `GET /health/ready`.
 */
data class HealthStatus(
    val status: String,
    val mysql: String,
    @SerializedName("locationStore")
    val locationStore: String
)

/**
 * Generic data envelope returned by successful CLMS backend responses.
 */
data class ApiDataEnvelope<T>(
    val data: T
)

/**
 * Structured error body returned by the CLMS backend.
 */
data class ApiErrorBody(
    val code: String,
    val message: String
)

/**
 * Error envelope returned by failed CLMS backend responses.
 */
data class ApiErrorEnvelope(
    val error: ApiErrorBody?,
    @SerializedName("traceId")
    val traceId: String? = null
)

/**
 * Exception representing a structured API or HTTP failure from the CLMS backend.
 */
class ClmsApiException(
    val httpStatus: Int,
    val errorCode: String,
    override val message: String
) : Exception(message)
