package com.postbox.mcp

import kotlinx.serialization.Serializable

@Serializable
data class ParcelEventDto(
    val id: String,
    val occurredAt: String,
    val status: String,
    val description: String,
    val location: String? = null,
)

@Serializable
data class MetadataFieldDto(
    val name: String,
    val label: String,
    val hint: String,
    val validationRegex: String? = null,
)

@Serializable
data class ParcelDto(
    val id: String,
    val trackingNumber: String,
    val carrier: String? = null,
    val detectionMethod: String? = null,
    val displayName: String,
    val status: String,
    val metadata: Map<String, String>? = null,
    val missingMetadata: List<MetadataFieldDto>? = null,
    val lastCheckedAt: String? = null,
    val lastCheckError: String? = null,
    val lastCheckErrorCode: String? = null,
    val rateLimitedUntil: String? = null,
    val estimatedDeliveryAt: String? = null,
    val createdAt: String,
    val archivedAt: String? = null,
    val latestEvent: ParcelEventDto? = null,
)

@Serializable
data class CreateParcelRequestDto(
    val trackingNumber: String,
    val displayName: String? = null,
    val carrier: String? = null,
    val metadata: Map<String, String>? = null,
)

@Serializable
data class DetectRequestDto(
    val trackingNumber: String,
    val carrier: String? = null,
    val metadata: Map<String, String>? = null,
)

@Serializable
data class DetectResponseDto(
    val trackingNumber: String,
    val carrier: String? = null,
    val method: String,
    val candidates: List<String>,
)

@Serializable
data class ApiErrorDto(
    val code: String,
    val message: String,
    val fields: List<MetadataFieldDto>? = null,
)

@Serializable
data class ErrorResponseDto(val error: ApiErrorDto)

@Serializable
data class LoginRequestDto(val email: String, val password: String)

@Serializable
data class LoginResponseDto(val token: String)
