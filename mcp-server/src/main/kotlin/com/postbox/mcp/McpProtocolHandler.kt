package com.postbox.mcp

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

class McpProtocolHandler(
    private val restClient: PostboxRestClient,
    private val json: Json = Json { ignoreUnknownKeys = true },
) {

    suspend fun handle(rawMessage: String, bearerToken: String): JsonRpcResponse {
        val request = try {
            json.decodeFromString<JsonRpcRequest>(rawMessage)
        } catch (_: Exception) {
            return JsonRpcResponse(id = JsonNull, error = JsonRpcError(PARSE_ERROR, "Parse error"))
        }
        if (request.jsonrpc != "2.0" || request.method.isEmpty()) {
            return JsonRpcResponse(id = request.id, error = JsonRpcError(INVALID_REQUEST, "Invalid request"))
        }
        if (request.id == null) return JsonRpcResponse(id = JsonNull)
        return try {
            val result = dispatch(request, bearerToken)
            JsonRpcResponse(id = request.id, result = result)
        } catch (e: ToolCallException) {
            JsonRpcResponse(id = request.id, result = toolErrorResult(e.message ?: "Tool error"))
        } catch (e: InvalidParamsException) {
            JsonRpcResponse(id = request.id, error = JsonRpcError(INVALID_PARAMS, e.message ?: "Invalid params"))
        } catch (_: Exception) {
            JsonRpcResponse(id = request.id, error = JsonRpcError(INTERNAL_ERROR, "Internal error"))
        }
    }

    private suspend fun dispatch(request: JsonRpcRequest, token: String): JsonElement {
        return when (request.method) {
            "initialize" -> handleInitialize(request)
            "notifications/initialized" -> JsonNull
            "ping" -> buildJsonObject { put("pong", JsonPrimitive(true)) }
            "tools/list" -> buildJsonObject {
                put("tools", JsonArray(Tools.all.map { tool ->
                    buildJsonObject {
                        put("name", JsonPrimitive(tool.name))
                        put("description", JsonPrimitive(tool.description))
                        put("inputSchema", tool.inputSchema)
                    }
                }))
            }
            "tools/call" -> handleToolCall(request, token)
            else -> throw ToolCallException("Unknown method: ${request.method}").also {
                throw UnknownMethodException(request.method)
            }
        }
    }

    private fun handleInitialize(request: JsonRpcRequest): JsonElement {
        val clientInfo = request.params?.jsonObject?.get("clientInfo")
        return buildJsonObject {
            put("protocolVersion", JsonPrimitive("2025-06-18"))
            put("capabilities", buildJsonObject {
                put("tools", buildJsonObject { put("listChanged", JsonPrimitive(false)) })
            })
            put("serverInfo", buildJsonObject {
                put("name", JsonPrimitive("postbox-mcp"))
                put("version", JsonPrimitive("0.1.0"))
            })
            clientInfo?.let { put("clientInfo", it) }
        }
    }

    private suspend fun handleToolCall(request: JsonRpcRequest, token: String): JsonElement {
        val params = request.params?.jsonObject ?: throw InvalidParamsException("Missing params")
        val name = params["name"]?.jsonPrimitive?.content ?: throw InvalidParamsException("Missing tool name")
        val args = params["arguments"]?.jsonObject ?: buildJsonObject {}
        if (!Tools.all.any { it.name == name }) {
            throw ToolCallException("Unknown tool: $name")
        }
        return try {
            when (name) {
                "list_parcels" -> {
                    val parcels = restClient.listParcels(token)
                    toolResult(JsonArray(parcels.map { parcelToJson(it) }))
                }
                "add_parcel" -> {
                    val trackingNumber = args["trackingNumber"]?.jsonPrimitive?.content
                        ?: throw InvalidParamsException("trackingNumber is required")
                    val carrier = optString(args, "carrier")
                    val displayName = optString(args, "displayName")
                    val metadata = optMetadata(args)
                    val parcel = restClient.createParcel(token, CreateParcelRequestDto(
                        trackingNumber = trackingNumber,
                        displayName = displayName,
                        carrier = carrier,
                        metadata = metadata,
                    ))
                    toolResult(parcelToJson(parcel))
                }
                "detect_carrier" -> {
                    val trackingNumber = args["trackingNumber"]?.jsonPrimitive?.content
                        ?: throw InvalidParamsException("trackingNumber is required")
                    val carrier = optString(args, "carrier")
                    val metadata = optMetadata(args)
                    val result = restClient.detectCarrier(token, DetectRequestDto(
                        trackingNumber = trackingNumber,
                        carrier = carrier,
                        metadata = metadata,
                    ))
                    toolResult(detectToJson(result))
                }
                "get_parcel" -> {
                    val id = args["id"]?.jsonPrimitive?.content ?: throw InvalidParamsException("id is required")
                    val parcel = restClient.getParcel(token, id)
                    toolResult(parcelToJson(parcel))
                }
                "get_parcel_events" -> {
                    val id = args["id"]?.jsonPrimitive?.content ?: throw InvalidParamsException("id is required")
                    val events = restClient.getParcelEvents(token, id)
                    toolResult(JsonArray(events.map { eventToJson(it) }))
                }
                "refresh_parcel" -> {
                    val id = args["id"]?.jsonPrimitive?.content ?: throw InvalidParamsException("id is required")
                    val parcel = restClient.refreshParcel(token, id)
                    toolResult(parcelToJson(parcel))
                }
                else -> throw ToolCallException("Unknown tool: $name")
            }
        } catch (e: PostboxApiException) {
            toolErrorResult("${e.status.value} ${e.code}: ${e.message}")
        }
    }
}

class ToolCallException(message: String) : Exception(message)
class UnknownMethodException(method: String) : Exception("Unknown method: $method")
class InvalidParamsException(message: String) : Exception(message)

private fun optString(args: JsonObject, key: String): String? =
    (args[key] as? JsonPrimitive)?.content

private fun optMetadata(args: JsonObject): Map<String, String>? =
    args["metadata"]?.jsonObject?.mapValues { it.value.jsonPrimitive.content }
