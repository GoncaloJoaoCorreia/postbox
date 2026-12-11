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
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class McpEdgeCaseTest {

    private val jsonHeaders = headersOf(HttpHeaders.ContentType, ContentType.Application.Json.toString())
    private val json = Json { ignoreUnknownKeys = true }

    private fun handlerWith(handler: suspend io.ktor.client.engine.mock.MockRequestHandleScope.(io.ktor.client.request.HttpRequestData) -> io.ktor.client.request.HttpResponseData): McpProtocolHandler {
        val mockClient = HttpClient(MockEngine(handler)) {
            install(ContentNegotiation) { json(Json { ignoreUnknownKeys = true }) }
        }
        return McpProtocolHandler(PostboxRestClient(McpConfig(postboxBaseUrl = "http://test.local"), mockClient))
    }

    @Test
    fun malformedJsonReturnsParseError() = runTest {
        val h = handlerWith { respond("[]", HttpStatusCode.OK, jsonHeaders) }
        val resp = h.handle("not json at all", "tok")
        assertNotNull(resp.error)
        assertEquals(PARSE_ERROR, resp.error!!.code)
    }

    @Test
    fun missingTrackingNumberReturnsInvalidParams() = runTest {
        val h = handlerWith { respond("[]", HttpStatusCode.OK, jsonHeaders) }
        val resp = h.handle(
            """{"jsonrpc":"2.0","id":1,"method":"tools/call","params":{"name":"add_parcel","arguments":{}}}""",
            "tok",
        )
        assertNotNull(resp.error)
        assertEquals(INVALID_PARAMS, resp.error!!.code)
    }

    @Test
    fun unknownToolNameReturnsToolError() = runTest {
        val h = handlerWith { respond("[]", HttpStatusCode.OK, jsonHeaders) }
        val resp = h.handle(
            """{"jsonrpc":"2.0","id":2,"method":"tools/call","params":{"name":"bogus_tool","arguments":{}}}""",
            "tok",
        )
        val result = json.decodeFromString<kotlinx.serialization.json.JsonObject>(json.encodeToString(resp.result!!))
        assertEquals("true", result["isError"]!!.jsonPrimitive.content)
    }

    @Test
    fun notificationWithoutIdReturnsNoError() = runTest {
        val h = handlerWith { respond("[]", HttpStatusCode.OK, jsonHeaders) }
        val resp = h.handle("""{"jsonrpc":"2.0","method":"notifications/initialized"}""", "tok")
        assertNull(resp.error)
    }

    @Test
    fun softErrorFieldsSurfacedInToolOutput() = runTest {
        val h = handlerWith {
            respond(
                """{"id":"p1","trackingNumber":"ABC","displayName":"ABC","status":"IN_TRANSIT","createdAt":"2026-01-01T00:00:00Z","latestEvent":null,"lastCheckError":"carrier unreachable","lastCheckErrorCode":"carrier_unreachable","rateLimitedUntil":null}""",
                HttpStatusCode.OK,
                jsonHeaders,
            )
        }
        val resp = h.handle(
            """{"jsonrpc":"2.0","id":3,"method":"tools/call","params":{"name":"get_parcel","arguments":{"id":"p1"}}}""",
            "tok",
        )
        val text = resp.result!!.jsonObject["content"]!!.jsonArray[0].jsonObject["text"]!!.jsonPrimitive.content
        assertTrue(text.contains("lastCheckError"))
        assertTrue(text.contains("carrier unreachable"))
        assertTrue(text.contains("carrier_unreachable"))
    }

    @Test
    fun missingMetadataSurfacedInToolOutput() = runTest {
        val h = handlerWith {
            respond(
                """{"id":"p1","trackingNumber":"ABC","displayName":"ABC","status":"UNKNOWN","createdAt":"2026-01-01T00:00:00Z","latestEvent":null,"missingMetadata":[{"name":"postcode","label":"Postcode","hint":"4 digits","validationRegex":"\\d{4}"}]}""",
                HttpStatusCode.OK,
                jsonHeaders,
            )
        }
        val resp = h.handle(
            """{"jsonrpc":"2.0","id":4,"method":"tools/call","params":{"name":"get_parcel","arguments":{"id":"p1"}}}""",
            "tok",
        )
        val text = resp.result!!.jsonObject["content"]!!.jsonArray[0].jsonObject["text"]!!.jsonPrimitive.content
        assertTrue(text.contains("missingMetadata"))
        assertTrue(text.contains("postcode"))
    }

    @Test
    fun detectCarrierToolReturnsCandidates() = runTest {
        val h = handlerWith {
            respond(
                """{"trackingNumber":"ABC","carrier":"dhl","method":"probe","candidates":["dhl","ctt"]}""",
                HttpStatusCode.OK,
                jsonHeaders,
            )
        }
        val resp = h.handle(
            """{"jsonrpc":"2.0","id":5,"method":"tools/call","params":{"name":"detect_carrier","arguments":{"trackingNumber":"ABC"}}}""",
            "tok",
        )
        val text = resp.result!!.jsonObject["content"]!!.jsonArray[0].jsonObject["text"]!!.jsonPrimitive.content
        assertTrue(text.contains("dhl"))
        assertTrue(text.contains("candidates"))
    }

    @Test
    fun getParcelEventsReturnsTimeline() = runTest {
        val h = handlerWith {
            respond(
                """[{"id":"e1","occurredAt":"2026-01-01T00:00:00Z","status":"PENDING","description":"Label created","location":null},{"id":"e2","occurredAt":"2026-01-02T00:00:00Z","status":"IN_TRANSIT","description":"In transit","location":"Lisbon"}]""",
                HttpStatusCode.OK,
                jsonHeaders,
            )
        }
        val resp = h.handle(
            """{"jsonrpc":"2.0","id":6,"method":"tools/call","params":{"name":"get_parcel_events","arguments":{"id":"p1"}}}""",
            "tok",
        )
        val text = resp.result!!.jsonObject["content"]!!.jsonArray[0].jsonObject["text"]!!.jsonPrimitive.content
        assertTrue(text.contains("e1"))
        assertTrue(text.contains("e2"))
        assertTrue(text.contains("Lisbon"))
    }
}
