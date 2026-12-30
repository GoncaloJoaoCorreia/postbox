package com.postbox.mcp

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

@Serializable
data class ToolDefinition(
    val name: String,
    val description: String,
    val inputSchema: JsonObject,
)

object Tools {
    val listParcels = ToolDefinition(
        name = "list_parcels",
        description = "List all parcels owned by the caller with status and latest event.",
        inputSchema = buildJsonObject {
            put("type", JsonPrimitive("object"))
            put("properties", buildJsonObject {})
            put("required", JsonArray(emptyList()))
        },
    )

    val addParcel = ToolDefinition(
        name = "add_parcel",
        description = "Add a parcel by tracking number. Carrier is auto-detected unless overridden.",
        inputSchema = buildJsonObject {
            put("type", JsonPrimitive("object"))
            put("properties", buildJsonObject {
                put("trackingNumber", buildJsonObject {
                    put("type", JsonPrimitive("string"))
                    put("description", JsonPrimitive("The tracking number"))
                })
                put("carrier", buildJsonObject {
                    put("type", JsonPrimitive("string"))
                    put("description", JsonPrimitive("Optional carrier override (e.g. dhl, ctt, postnl, dpd, paack, ecoscooting)"))
                })
                put("displayName", buildJsonObject {
                    put("type", JsonPrimitive("string"))
                    put("description", JsonPrimitive("Optional display name, defaults to the tracking number"))
                })
                put("metadata", buildJsonObject {
                    put("type", JsonPrimitive("object"))
                    put("description", JsonPrimitive("Carrier-specific metadata (e.g. postcode)"))
                })
            })
            put("required", JsonArray(listOf(JsonPrimitive("trackingNumber"))))
        },
    )

    val detectCarrier = ToolDefinition(
        name = "detect_carrier",
        description = "Dry-run carrier detection for a tracking number without saving.",
        inputSchema = buildJsonObject {
            put("type", JsonPrimitive("object"))
            put("properties", buildJsonObject {
                put("trackingNumber", buildJsonObject {
                    put("type", JsonPrimitive("string"))
                })
                put("carrier", buildJsonObject {
                    put("type", JsonPrimitive("string"))
                })
                put("metadata", buildJsonObject {
                    put("type", JsonPrimitive("object"))
                })
            })
            put("required", JsonArray(listOf(JsonPrimitive("trackingNumber"))))
        },
    )

    val getParcel = ToolDefinition(
        name = "get_parcel",
        description = "Get full parcel detail by id.",
        inputSchema = buildJsonObject {
            put("type", JsonPrimitive("object"))
            put("properties", buildJsonObject {
                put("id", buildJsonObject {
                    put("type", JsonPrimitive("string"))
                    put("description", JsonPrimitive("The parcel id"))
                })
            })
            put("required", JsonArray(listOf(JsonPrimitive("id"))))
        },
    )

    val getParcelEvents = ToolDefinition(
        name = "get_parcel_events",
        description = "Get the normalized event timeline for a parcel by id.",
        inputSchema = buildJsonObject {
            put("type", JsonPrimitive("object"))
            put("properties", buildJsonObject {
                put("id", buildJsonObject {
                    put("type", JsonPrimitive("string"))
                    put("description", JsonPrimitive("The parcel id"))
                })
            })
            put("required", JsonArray(listOf(JsonPrimitive("id"))))
        },
    )

    val refreshParcel = ToolDefinition(
        name = "refresh_parcel",
        description = "Force a carrier re-check for a parcel by id.",
        inputSchema = buildJsonObject {
            put("type", JsonPrimitive("object"))
            put("properties", buildJsonObject {
                put("id", buildJsonObject {
                    put("type", JsonPrimitive("string"))
                    put("description", JsonPrimitive("The parcel id"))
                })
            })
            put("required", JsonArray(listOf(JsonPrimitive("id"))))
        },
    )

    val all = listOf(listParcels, addParcel, detectCarrier, getParcel, getParcelEvents, refreshParcel)
}

fun parcelToJson(p: ParcelDto): JsonObject = buildJsonObject {
    put("id", JsonPrimitive(p.id))
    put("trackingNumber", JsonPrimitive(p.trackingNumber))
    p.carrier?.let { put("carrier", JsonPrimitive(it)) }
    p.detectionMethod?.let { put("detectionMethod", JsonPrimitive(it)) }
    put("displayName", JsonPrimitive(p.displayName))
    put("status", JsonPrimitive(p.status))
    p.metadata?.let { meta ->
        put("metadata", buildJsonObject { meta.forEach { (k, v) -> put(k, JsonPrimitive(v)) } })
    }
    p.missingMetadata?.let { fields ->
        put("missingMetadata", JsonArray(fields.map { f ->
            buildJsonObject {
                put("name", JsonPrimitive(f.name))
                put("label", JsonPrimitive(f.label))
                put("hint", JsonPrimitive(f.hint))
                f.validationRegex?.let { put("validationRegex", JsonPrimitive(it)) }
            }
        }))
    }
    p.lastCheckedAt?.let { put("lastCheckedAt", JsonPrimitive(it)) }
    p.lastCheckError?.let { put("lastCheckError", JsonPrimitive(it)) }
    p.lastCheckErrorCode?.let { put("lastCheckErrorCode", JsonPrimitive(it)) }
    p.rateLimitedUntil?.let { put("rateLimitedUntil", JsonPrimitive(it)) }
    p.estimatedDeliveryAt?.let { put("estimatedDeliveryAt", JsonPrimitive(it)) }
    put("createdAt", JsonPrimitive(p.createdAt))
    p.archivedAt?.let { put("archivedAt", JsonPrimitive(it)) }
    p.latestEvent?.let { e -> put("latestEvent", eventToJson(e)) }
}

fun eventToJson(e: ParcelEventDto): JsonObject = buildJsonObject {
    put("id", JsonPrimitive(e.id))
    put("occurredAt", JsonPrimitive(e.occurredAt))
    put("status", JsonPrimitive(e.status))
    put("description", JsonPrimitive(e.description))
    e.location?.let { put("location", JsonPrimitive(it)) }
}

fun detectToJson(d: DetectResponseDto): JsonObject = buildJsonObject {
    put("trackingNumber", JsonPrimitive(d.trackingNumber))
    d.carrier?.let { put("carrier", JsonPrimitive(it)) }
    put("method", JsonPrimitive(d.method))
    put("candidates", JsonArray(d.candidates.map { JsonPrimitive(it) }))
}

fun toolResult(content: JsonElement, isError: Boolean = false): JsonObject = buildJsonObject {
    put("content", JsonArray(listOf(buildJsonObject {
        put("type", JsonPrimitive("text"))
        put("text", JsonPrimitive(kotlinx.serialization.json.Json.encodeToString(content)))
    })))
    put("isError", JsonPrimitive(isError))
}

fun toolErrorResult(message: String): JsonObject = toolResult(JsonPrimitive(message), isError = true)
