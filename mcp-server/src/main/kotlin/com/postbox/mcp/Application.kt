package com.postbox.mcp

import com.auth0.jwt.JWT
import com.auth0.jwt.algorithms.Algorithm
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

fun Application.mcpModule(config: McpConfig, handler: McpProtocolHandler) {
    val algorithm = Algorithm.HMAC256(config.jwtSecret.ifEmpty { "dev-secret" })
    val restClient = PostboxRestClient(config)
    val oauth = OAuthService(config.jwtSecret.ifEmpty { "dev-secret" }, restClient)
    val baseUrl = "http://localhost:${config.mcpPort}"
    oauthRoutes(oauth, baseUrl)
    mcpHttpRoutes(handler) { token ->
        oauth.verifyAccessToken(token) != null
    }
}

fun main() {
    val config = McpConfig()
    val restClient = PostboxRestClient(config)
    val protocolHandler = McpProtocolHandler(restClient)
    when (config.mcpTransport) {
        "http" -> {
            embeddedServer(Netty, host = "0.0.0.0", port = config.mcpPort) {
                mcpModule(config, protocolHandler)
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
