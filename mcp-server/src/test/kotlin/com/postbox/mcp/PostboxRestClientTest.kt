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
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class PostboxRestClientTest {

    private val jsonHeaders = headersOf(HttpHeaders.ContentType, ContentType.Application.Json.toString())

    private fun clientWith(handler: suspend MockRequestHandleScope.(HttpRequestData) -> HttpResponseData): PostboxRestClient {
        val config = McpConfig(postboxBaseUrl = "http://test.local")
        val mockClient = HttpClient(MockEngine(handler)) {
            install(ContentNegotiation) {
                json(Json { ignoreUnknownKeys = true })
            }
        }
        return PostboxRestClient(config, mockClient)
    }

    @Test
    fun listParcelsSendsBearerToken() = runTest {
        var capturedAuth: String? = null
        val client = clientWith { req ->
            capturedAuth = req.headers[HttpHeaders.Authorization]
            respond("""[{"id":"p1","trackingNumber":"ABC","displayName":"ABC","status":"IN_TRANSIT","createdAt":"2026-01-01T00:00:00Z","latestEvent":null}]""", HttpStatusCode.OK, jsonHeaders)
        }
        val parcels = client.listParcels("my-token")
        assertEquals(1, parcels.size)
        assertEquals("p1", parcels[0].id)
        assertEquals("Bearer my-token", capturedAuth)
    }

    @Test
    fun createParcelPostsJson() = runTest {
        var capturedBody: String? = null
        val client = clientWith { req ->
            capturedBody = String(req.body.toString().toByteArray()).ifEmpty { null }
            respond("""{"id":"p2","trackingNumber":"XYZ","displayName":"XYZ","status":"UNKNOWN","createdAt":"2026-01-01T00:00:00Z","latestEvent":null}""", HttpStatusCode.Created, jsonHeaders)
        }
        val parcel = client.createParcel("tok", CreateParcelRequestDto(trackingNumber = "XYZ"))
        assertEquals("p2", parcel.id)
        assertEquals("XYZ", parcel.trackingNumber)
    }

    @Test
    fun detectCarrierReturnsResult() = runTest {
        val client = clientWith {
            respond("""{"trackingNumber":"ABC","carrier":"dhl","method":"probe","candidates":["dhl"]}""", HttpStatusCode.OK, jsonHeaders)
        }
        val result = client.detectCarrier("tok", DetectRequestDto(trackingNumber = "ABC"))
        assertEquals("dhl", result.carrier)
        assertEquals("probe", result.method)
    }

    @Test
    fun getParcelReturnsDetail() = runTest {
        val client = clientWith {
            respond("""{"id":"p1","trackingNumber":"ABC","displayName":"ABC","status":"DELIVERED","createdAt":"2026-01-01T00:00:00Z","latestEvent":{"id":"e1","occurredAt":"2026-01-02T00:00:00Z","status":"DELIVERED","description":"Delivered","location":null}}""", HttpStatusCode.OK, jsonHeaders)
        }
        val parcel = client.getParcel("tok", "p1")
        assertEquals("DELIVERED", parcel.status)
        assertEquals("e1", parcel.latestEvent?.id)
    }

    @Test
    fun getParcelEventsReturnsList() = runTest {
        val client = clientWith {
            respond("""[{"id":"e2","occurredAt":"2026-01-03T00:00:00Z","status":"IN_TRANSIT","description":"In transit","location":"Lisbon"}]""", HttpStatusCode.OK, jsonHeaders)
        }
        val events = client.getParcelEvents("tok", "p1")
        assertEquals(1, events.size)
        assertEquals("Lisbon", events[0].location)
    }

    @Test
    fun refreshParcelPostsAndReturnsParcel() = runTest {
        val client = clientWith {
            respond("""{"id":"p1","trackingNumber":"ABC","displayName":"ABC","status":"IN_TRANSIT","createdAt":"2026-01-01T00:00:00Z","latestEvent":null}""", HttpStatusCode.OK, jsonHeaders)
        }
        val parcel = client.refreshParcel("tok", "p1")
        assertEquals("IN_TRANSIT", parcel.status)
    }

    @Test
    fun errorResponseThrowsApiException() = runTest {
        val client = clientWith {
            respond("""{"error":{"code":"parcel-not-found","message":"No parcel with this id exists"}}""", HttpStatusCode.NotFound, jsonHeaders)
        }
        val ex = assertFailsWith<PostboxApiException> { client.getParcel("tok", "missing") }
        assertEquals(HttpStatusCode.NotFound, ex.status)
        assertEquals("parcel-not-found", ex.code)
        assertTrue(ex.message!!.contains("No parcel"))
    }
}
