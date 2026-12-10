package com.example.clms.domain.model

import com.google.gson.annotations.SerializedName

/**
 * Request body for creating a child profile (`POST /api/v1/children`).
 */
data class CreateChildRequest(
    @SerializedName("fullName")
    val fullName: String,
    @SerializedName("birthDate")
    val birthDate: String? = null,
    @SerializedName("relationshipType")
    val relationshipType: String = "PARENT"
)

/**
 * Child profile returned by the CLMS backend.
 */
data class ChildProfile(
    @SerializedName("childId")
    val childId: String,
    @SerializedName("fullName")
    val fullName: String,
    @SerializedName("birthDate")
    val birthDate: String?,
    @SerializedName("childStatus")
    val childStatus: String,
    @SerializedName("accessRole")
    val accessRole: String? = null,
    @SerializedName("createdAt")
    val createdAt: String,
    @SerializedName("updatedAt")
    val updatedAt: String
)
