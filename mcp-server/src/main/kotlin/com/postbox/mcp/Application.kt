package com.postbox.mcp

import io.ktor.serialization.kotlinx.json.json
import io.ktor.server.application.Application
import io.ktor.server.application.install
import io.ktor.server.engine.embeddedServer
import io.ktor.server.netty.Netty
import io.ktor.server.plugins.contentnegotiation.ContentNegotiation
import io.ktor.server.response.respond
import io.ktor.server.routing.get
import io.ktor.server.routing.routing
import kotlinx.serialization.Serializable

@Serializable
data class HealthStatus(val status: String)

fun Application.module() {
    install(ContentNegotiation) {
        json()
    }
    routing {
        get("/healthz") {
            call.respond(HealthStatus(status = "ok"))
        }
    }
}

fun main() {
    val config = McpConfig()
    val restClient = PostboxRestClient(config)
    val protocolHandler = McpProtocolHandler(restClient)
    when (config.mcpTransport) {
        "http" -> {
            embeddedServer(Netty, host = "0.0.0.0", port = config.mcpPort) {
                module()
            }.start(wait = true)
        }
        else -> {
            val token = config.postboxUserToken
                ?: run {
                    System.err.println("POSTBOX_USER_TOKEN is required for stdio transport")
                    kotlin.system.exitProcess(1)
                }
            StdioTransport(
                handler = protocolHandler,
                token = token,
                input = System.`in`.bufferedReader(),
                output = System.out,
            ).run()
        }
    }
}
