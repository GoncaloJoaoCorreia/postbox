package com.postbox.mcp

import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.serialization.kotlinx.json.json
import io.ktor.server.application.install
import io.ktor.server.plugins.contentnegotiation.ContentNegotiation
import io.ktor.server.testing.testApplication
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class HttpTransportTest {

    private val json = Json { ignoreUnknownKeys = true }

    @Test
    fun healthzReturnsOk() = testApplication {
        application { module() }
        val response = client.get("/healthz")
        assertEquals(HttpStatusCode.OK, response.status)
    }

    @Test
    fun mcpEndpointRejectsMissingToken() = testApplication {
        application {
            install(ContentNegotiation) {
                json(Json { ignoreUnknownKeys = true })
            }
            val config = McpConfig(jwtSecret = "test-secret")
            mcpModule(config, McpProtocolHandler(PostboxRestClient(config)))
        }
        val response = client.post("/mcp") {
            header(HttpHeaders.ContentType, ContentType.Application.Json)
            setBody("""{"jsonrpc":"2.0","id":1,"method":"ping"}""")
        }
        assertEquals(HttpStatusCode.Unauthorized, response.status)
        assertNotNull(response.headers[HttpHeaders.WWWAuthenticate])
    }

    @Test
    fun mcpEndpointAcceptsValidToken() = testApplication {
        val secret = "test-secret"
        application {
            install(ContentNegotiation) {
                json(Json { ignoreUnknownKeys = true })
            }
            val config = McpConfig(jwtSecret = secret, postboxBaseUrl = "http://test.local")
            mcpModule(config, McpProtocolHandler(PostboxRestClient(config)))
        }
        val token = com.auth0.jwt.JWT.create()
            .withSubject("user1")
            .sign(com.auth0.jwt.algorithms.Algorithm.HMAC256(secret))
        val response = client.post("/mcp") {
            header(HttpHeaders.Authorization, "Bearer $token")
            header(HttpHeaders.ContentType, ContentType.Application.Json)
            setBody("""{"jsonrpc":"2.0","id":1,"method":"ping"}""")
        }
        assertEquals(HttpStatusCode.OK, response.status)
        val body = json.decodeFromString<JsonRpcResponse>(response.bodyAsText())
        assertEquals(1, body.id!!.jsonPrimitive.content.toInt())
        assertNotNull(body.result)
        assertNotNull(response.headers["Mcp-Session-Id"])
        assertTrue(response.headers["Mcp-Session-Id"]!!.isNotBlank())
    }
}
