package com.postbox.mcp

import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.MockRequestHandleScope
import io.ktor.client.engine.mock.respond
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.request.HttpRequestData
import io.ktor.client.request.HttpResponseData
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import io.ktor.serialization.kotlinx.json.json
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class McpProtocolHandlerTest {

    private val jsonHeaders = headersOf(HttpHeaders.ContentType, ContentType.Application.Json.toString())
    private val json = Json { ignoreUnknownKeys = true }

    private fun handlerWith(handler: suspend MockRequestHandleScope.(HttpRequestData) -> HttpResponseData): McpProtocolHandler {
        val config = McpConfig(postboxBaseUrl = "http://test.local")
        val mockClient = HttpClient(MockEngine(handler)) {
            install(ContentNegotiation) {
                json(Json { ignoreUnknownKeys = true })
            }
        }
        return McpProtocolHandler(PostboxRestClient(config, mockClient))
    }

    @Test
    fun initializeReturnsServerInfo() = runTest {
        val h = handlerWith { respond("[]", HttpStatusCode.OK, jsonHeaders) }
        val resp = h.handle("""{"jsonrpc":"2.0","id":1,"method":"initialize","params":{"clientInfo":{"name":"test","version":"1.0"}}}""", "tok")
        assertNull(resp.error)
        assertEquals("postbox-mcp", resp.result!!.jsonObject["serverInfo"]!!.jsonObject["name"]!!.jsonPrimitive.content)
    }

    @Test
    fun toolsListReturnsSixTools() = runTest {
        val h = handlerWith { respond("[]", HttpStatusCode.OK, jsonHeaders) }
        val resp = h.handle("""{"jsonrpc":"2.0","id":2,"method":"tools/list"}""", "tok")
        val tools = resp.result!!.jsonObject["tools"]!!.jsonArray
        assertEquals(6, tools.size)
    }

    @Test
    fun listParcelsToolCallsBackend() = runTest {
        val h = handlerWith {
            respond("""[{"id":"p1","trackingNumber":"ABC","displayName":"ABC","status":"IN_TRANSIT","createdAt":"2026-01-01T00:00:00Z","latestEvent":null}]""", HttpStatusCode.OK, jsonHeaders)
        }
        val resp = h.handle("""{"jsonrpc":"2.0","id":3,"method":"tools/call","params":{"name":"list_parcels","arguments":{}}}""", "tok")
        assertNull(resp.error)
        val content = resp.result!!.jsonObject["content"]!!.jsonArray[0].jsonObject
        assertTrue(content["text"]!!.jsonPrimitive.content.contains("p1"))
    }

    @Test
    fun addParcelToolCallsBackend() = runTest {
        val h = handlerWith {
            respond("""{"id":"p9","trackingNumber":"XYZ","displayName":"XYZ","status":"UNKNOWN","createdAt":"2026-01-01T00:00:00Z","latestEvent":null}""", HttpStatusCode.Created, jsonHeaders)
        }
        val resp = h.handle("""{"jsonrpc":"2.0","id":4,"method":"tools/call","params":{"name":"add_parcel","arguments":{"trackingNumber":"XYZ"}}}""", "tok")
        assertTrue(resp.result!!.jsonObject["content"]!!.jsonArray[0].jsonObject["text"]!!.jsonPrimitive.content.contains("p9"))
    }

    @Test
    fun unknownMethodReturnsError() = runTest {
        val h = handlerWith { respond("[]", HttpStatusCode.OK, jsonHeaders) }
        val resp = h.handle("""{"jsonrpc":"2.0","id":5,"method":"bogus"}""", "tok")
        assertNotNull(resp.error)
    }

    @Test
    fun pingReturnsPong() = runTest {
        val h = handlerWith { respond("[]", HttpStatusCode.OK, jsonHeaders) }
        val resp = h.handle("""{"jsonrpc":"2.0","id":6,"method":"ping"}""", "tok")
        assertNull(resp.error)
        assertNotNull(resp.result)
    }

    @Test
    fun backendErrorBecomesToolError() = runTest {
        val h = handlerWith {
            respond("""{"error":{"code":"parcel-not-found","message":"No parcel with this id exists"}}""", HttpStatusCode.NotFound, jsonHeaders)
        }
        val resp = h.handle("""{"jsonrpc":"2.0","id":7,"method":"tools/call","params":{"name":"get_parcel","arguments":{"id":"missing"}}}""", "tok")
        val result = resp.result!!.jsonObject
        assertEquals(true, result["isError"]!!.jsonPrimitive.content.toBoolean())
    }
}
