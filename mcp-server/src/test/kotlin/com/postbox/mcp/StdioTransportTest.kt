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
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.io.BufferedReader
import java.io.ByteArrayOutputStream
import java.io.PrintStream
import java.io.StringReader
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class StdioTransportTest {

    private val jsonHeaders = headersOf(HttpHeaders.ContentType, ContentType.Application.Json.toString())

    @Test
    fun processesNewlineDelimitedJsonRpc() = runTest {
        val mockClient = HttpClient(MockEngine {
            respond("""[]""", HttpStatusCode.OK, jsonHeaders)
        }) {
            install(ContentNegotiation) {
                json(Json { ignoreUnknownKeys = true })
            }
        }
        val handler = McpProtocolHandler(PostboxRestClient(McpConfig(postboxBaseUrl = "http://test.local"), mockClient))
        val input = BufferedReader(StringReader(
            """{"jsonrpc":"2.0","id":1,"method":"ping"}""" + "\n" +
            """{"jsonrpc":"2.0","id":2,"method":"tools/list"}""" + "\n"
        ))
        val baos = ByteArrayOutputStream()
        val output = PrintStream(baos)
        StdioTransport(handler, "tok", input, output).run()
        val lines = baos.toString().trim().lines()
        assertEquals(2, lines.size)
        val json = Json { ignoreUnknownKeys = true }
        val resp1 = json.decodeFromString<JsonRpcResponse>(lines[0])
        assertEquals(1, resp1.id!!.jsonPrimitive.content.toInt())
        val resp2 = json.decodeFromString<JsonRpcResponse>(lines[1])
        assertEquals(2, resp2.id!!.jsonPrimitive.content.toInt())
        assertTrue(resp2.result!!.jsonObject.containsKey("tools"))
    }

    @Test
    fun skipsBlankLines() = runTest {
        val mockClient = HttpClient(MockEngine {
            respond("""[]""", HttpStatusCode.OK, jsonHeaders)
        }) {
            install(ContentNegotiation) {
                json(Json { ignoreUnknownKeys = true })
            }
        }
        val handler = McpProtocolHandler(PostboxRestClient(McpConfig(postboxBaseUrl = "http://test.local"), mockClient))
        val input = BufferedReader(StringReader("\n\n" + """{"jsonrpc":"2.0","id":1,"method":"ping"}""" + "\n"))
        val baos = ByteArrayOutputStream()
        StdioTransport(handler, "tok", input, PrintStream(baos)).run()
        val lines = baos.toString().trim().lines()
        assertEquals(1, lines.size)
    }
}
