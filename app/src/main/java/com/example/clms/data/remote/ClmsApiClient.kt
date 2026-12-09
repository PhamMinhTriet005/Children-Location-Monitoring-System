package com.example.clms.data.remote

import com.example.clms.domain.model.AlertResult
import com.example.clms.domain.model.ApiDataEnvelope
import com.example.clms.domain.model.ApiErrorEnvelope
import com.example.clms.domain.model.AuthTokenResult
import com.example.clms.domain.model.ChildProfile
import com.example.clms.domain.model.ClmsApiException
import com.example.clms.domain.model.CreateChildRequest
import com.example.clms.domain.model.DeviceRegisterRequest
import com.example.clms.domain.model.DeviceRegistrationResult
import com.example.clms.domain.model.HealthStatus
import com.example.clms.domain.model.IngestionResult
import com.example.clms.domain.model.LatestLocation
import com.example.clms.domain.model.LoginRequest
import com.example.clms.domain.model.ParentAccount
import com.example.clms.domain.model.RegisterRequest
import com.example.clms.domain.model.SosPayload
import com.example.clms.domain.model.TelemetryPayload
import com.example.clms.domain.model.TrackingDevice
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import java.lang.reflect.Type
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody

/**
 * OkHttp + Gson REST client for the CLMS FastAPI backend (`/api/v1`).
 */
class ClmsApiClient(
    private val baseUrlProvider: () -> String,
    private val httpClient: OkHttpClient = defaultHttpClient(),
    private val gson: Gson = Gson()
) {
    suspend fun checkHealthReady(): Result<HealthStatus> {
        return execute(
            method = "GET",
            path = "/health/ready",
            responseType = object : TypeToken<ApiDataEnvelope<HealthStatus>>() {}.type
        )
    }

    suspend fun login(username: String, password: String): Result<AuthTokenResult> {
        return execute(
            method = "POST",
            path = "/api/v1/auth/login",
            bodyObject = LoginRequest(username = username.trim(), password = password),
            responseType = object : TypeToken<ApiDataEnvelope<AuthTokenResult>>() {}.type
        )
    }

    suspend fun registerParent(request: RegisterRequest): Result<ParentAccount> {
        return execute(
            method = "POST",
            path = "/api/v1/auth/register",
            bodyObject = request,
            responseType = object : TypeToken<ApiDataEnvelope<ParentAccount>>() {}.type
        )
    }

    suspend fun getCurrentParent(accessToken: String): Result<ParentAccount> {
        return execute(
            method = "GET",
            path = "/api/v1/auth/me",
            bearerToken = accessToken,
            responseType = object : TypeToken<ApiDataEnvelope<ParentAccount>>() {}.type
        )
    }

    suspend fun listChildren(accessToken: String): Result<List<ChildProfile>> {
        return execute(
            method = "GET",
            path = "/api/v1/children",
            bearerToken = accessToken,
            responseType = object : TypeToken<ApiDataEnvelope<List<ChildProfile>>>() {}.type
        )
    }

    suspend fun createChild(accessToken: String, request: CreateChildRequest): Result<ChildProfile> {
        return execute(
            method = "POST",
            path = "/api/v1/children",
            bearerToken = accessToken,
            bodyObject = request,
            responseType = object : TypeToken<ApiDataEnvelope<ChildProfile>>() {}.type
        )
    }

    suspend fun listAllDevices(accessToken: String): Result<List<TrackingDevice>> {
        return execute(
            method = "GET",
            path = "/api/v1/devices",
            bearerToken = accessToken,
            responseType = object : TypeToken<ApiDataEnvelope<List<TrackingDevice>>>() {}.type
        )
    }

    suspend fun listDevices(accessToken: String, childId: String): Result<List<TrackingDevice>> {
        return execute(
            method = "GET",
            path = "/api/v1/children/$childId/devices",
            bearerToken = accessToken,
            responseType = object : TypeToken<ApiDataEnvelope<List<TrackingDevice>>>() {}.type
        )
    }

    suspend fun registerDevice(
        accessToken: String,
        childId: String,
        request: DeviceRegisterRequest
    ): Result<DeviceRegistrationResult> {
        return execute(
            method = "POST",
            path = "/api/v1/children/$childId/devices",
            bearerToken = accessToken,
            bodyObject = request,
            responseType = object : TypeToken<ApiDataEnvelope<DeviceRegistrationResult>>() {}.type
        )
    }

    suspend fun revokeDeviceById(
        accessToken: String,
        deviceId: String
    ): Result<Map<String, String>> {
        return execute(
            method = "DELETE",
            path = "/api/v1/devices/$deviceId",
            bearerToken = accessToken,
            responseType = object : TypeToken<ApiDataEnvelope<Map<String, String>>>() {}.type
        )
    }

    suspend fun revokeDevice(
        accessToken: String,
        childId: String,
        deviceId: String
    ): Result<Map<String, String>> {
        return execute(
            method = "DELETE",
            path = "/api/v1/children/$childId/devices/$deviceId",
            bearerToken = accessToken,
            responseType = object : TypeToken<ApiDataEnvelope<Map<String, String>>>() {}.type
        )
    }

    suspend fun getLatestLocation(accessToken: String, childId: String): Result<LatestLocation> {
        return execute(
            method = "GET",
            path = "/api/v1/children/$childId/locations/latest",
            bearerToken = accessToken,
            responseType = object : TypeToken<ApiDataEnvelope<LatestLocation>>() {}.type
        )
    }

    suspend fun sendTelemetryHttp(
        payload: TelemetryPayload,
        deviceToken: String
    ): Result<IngestionResult> {
        return execute(
            method = "POST",
            path = "/api/v1/realtime/telemetry",
            deviceToken = deviceToken,
            bodyObject = payload,
            responseType = object : TypeToken<ApiDataEnvelope<IngestionResult>>() {}.type
        )
    }

    suspend fun sendSosHttp(payload: SosPayload, deviceToken: String): Result<AlertResult> {
        return execute(
            method = "POST",
            path = "/api/v1/realtime/sos",
            deviceToken = deviceToken,
            bodyObject = payload,
            responseType = object : TypeToken<ApiDataEnvelope<AlertResult>>() {}.type
        )
    }

    private suspend fun <T> execute(
        method: String,
        path: String,
        bearerToken: String? = null,
        deviceToken: String? = null,
        bodyObject: Any? = null,
        responseType: Type
    ): Result<T> = withContext(Dispatchers.IO) {
        runCatching {
            val baseUrl = baseUrlProvider().trim().trimEnd('/')
            val url = "$baseUrl$path"
            val requestBody = bodyObject?.let {
                gson.toJson(it).toRequestBody(JSON_MEDIA_TYPE)
            }
            val request = Request.Builder()
                .url(url)
                .apply {
                    if (bearerToken != null) {
                        header("Authorization", "Bearer $bearerToken")
                    }
                    if (deviceToken != null) {
                        header("X-Device-Token", deviceToken)
                    }
                    when (method) {
                        "GET" -> get()
                        "POST" -> post(requestBody ?: "".toRequestBody(JSON_MEDIA_TYPE))
                        "DELETE" -> delete(requestBody)
                        else -> method(method, requestBody)
                    }
                }
                .build()

            httpClient.newCall(request).execute().use { response ->
                val rawBody = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    throw parseApiError(response.code, rawBody)
                }
                val envelope: ApiDataEnvelope<T> = gson.fromJson(rawBody, responseType)
                envelope.data
            }
        }
    }

    private fun parseApiError(httpStatus: Int, rawBody: String): ClmsApiException {
        val parsed = runCatching {
            gson.fromJson(rawBody, ApiErrorEnvelope::class.java)
        }.getOrNull()
        val code = parsed?.error?.code ?: "HTTP_$httpStatus"
        val message = parsed?.error?.message ?: rawBody.ifBlank { "HTTP error $httpStatus" }
        return ClmsApiException(httpStatus = httpStatus, errorCode = code, message = message)
    }

    companion object {
        private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()
        private const val TIMEOUT_SECONDS = 15L

        fun defaultHttpClient(): OkHttpClient {
            return OkHttpClient.Builder()
                .connectTimeout(TIMEOUT_SECONDS, TimeUnit.SECONDS)
                .readTimeout(TIMEOUT_SECONDS, TimeUnit.SECONDS)
                .writeTimeout(TIMEOUT_SECONDS, TimeUnit.SECONDS)
                .build()
        }
    }
}
