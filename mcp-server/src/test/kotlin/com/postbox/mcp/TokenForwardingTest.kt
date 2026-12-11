package com.postbox.mcp

import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import io.ktor.serialization.kotlinx.json.json
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonPrimitive
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class TokenForwardingTest {

    private val jsonHeaders = headersOf(HttpHeaders.ContentType, ContentType.Application.Json.toString())

    @Test
    fun mcpToolCallForwardsBearerTokenToBackend() = runTest {
        var capturedAuth: String? = null
        val mockClient = HttpClient(MockEngine { req ->
            capturedAuth = req.headers[HttpHeaders.Authorization]
            respond("""[]""", HttpStatusCode.OK, jsonHeaders)
        }) {
            install(ContentNegotiation) { json(Json { ignoreUnknownKeys = true }) }
        }
        val restClient = PostboxRestClient(McpConfig(postboxBaseUrl = "http://test.local"), mockClient)
        val handler = McpProtocolHandler(restClient)
        val resp = handler.handle(
            """{"jsonrpc":"2.0","id":1,"method":"tools/call","params":{"name":"list_parcels","arguments":{}}}""",
            "user-jwt-token",
        )
        assertEquals("Bearer user-jwt-token", capturedAuth)
        assertTrue(resp.error == null)
    }

    @Test
    fun backend401BecomesToolError() = runTest {
        val mockClient = HttpClient(MockEngine {
            respond("""{"error":{"code":"unauthorized","message":"A valid bearer token is required"}}""", HttpStatusCode.Unauthorized, jsonHeaders)
        }) {
            install(ContentNegotiation) { json(Json { ignoreUnknownKeys = true }) }
        }
        val restClient = PostboxRestClient(McpConfig(postboxBaseUrl = "http://test.local"), mockClient)
        val handler = McpProtocolHandler(restClient)
        val resp = handler.handle(
            """{"jsonrpc":"2.0","id":2,"method":"tools/call","params":{"name":"list_parcels","arguments":{}}}""",
            "expired-token",
        )
        val resultJson = Json.decodeFromString<kotlinx.serialization.json.JsonObject>(Json.encodeToString(resp.result!!))
        assertEquals("true", resultJson["isError"]!!.jsonPrimitive.content)
    }

    @Test
    fun backend403BecomesToolError() = runTest {
        val mockClient = HttpClient(MockEngine {
            respond("""{"error":{"code":"forbidden","message":"Admin role required"}}""", HttpStatusCode.Forbidden, jsonHeaders)
        }) {
            install(ContentNegotiation) { json(Json { ignoreUnknownKeys = true }) }
        }
        val restClient = PostboxRestClient(McpConfig(postboxBaseUrl = "http://test.local"), mockClient)
        val handler = McpProtocolHandler(restClient)
        val resp = handler.handle(
            """{"jsonrpc":"2.0","id":3,"method":"tools/call","params":{"name":"get_parcel","arguments":{"id":"p1"}}}""",
            "user-token",
        )
        val resultJson = Json.decodeFromString<kotlinx.serialization.json.JsonObject>(Json.encodeToString(resp.result!!))
        assertEquals("true", resultJson["isError"]!!.jsonPrimitive.content)
    }
}
