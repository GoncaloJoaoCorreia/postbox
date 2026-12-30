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
    val transport = System.getenv("MCP_TRANSPORT") ?: "stdio"
    if (transport == "http") {
        val port = System.getenv("MCP_PORT")?.toIntOrNull() ?: 8081
        embeddedServer(Netty, host = "0.0.0.0", port = port) {
            module()
        }.start(wait = true)
    }
}
