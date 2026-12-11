package com.postbox.mcp

import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import java.io.BufferedReader
import java.io.InputStream
import java.io.PrintStream

class StdioTransport(
    private val handler: McpProtocolHandler,
    private val token: String,
    private val input: BufferedReader,
    private val output: PrintStream,
    private val errorStream: PrintStream = System.err,
    private val json: Json = Json { ignoreUnknownKeys = true },
) {
    fun run() {
        try {
            while (true) {
                val line = input.readLine() ?: break
                if (line.isBlank()) continue
                val response = runBlocking { handler.handle(line, token) }
                output.println(json.encodeToString(JsonRpcResponse.serializer(), response))
                output.flush()
            }
        } catch (e: Exception) {
            errorStream.println("stdio transport error: ${e.message}")
        }
    }
}
