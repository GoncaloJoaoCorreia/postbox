package com.postbox.mcp

import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.server.application.Application
import io.ktor.server.application.install
import io.ktor.server.request.receiveText
import io.ktor.server.response.respond
import io.ktor.server.response.respondText
import io.ktor.server.routing.get
import io.ktor.server.routing.post
import io.ktor.server.routing.route
import io.ktor.server.routing.routing
import io.ktor.serialization.kotlinx.json.json
import io.ktor.server.plugins.contentnegotiation.ContentNegotiation
import java.util.UUID

fun Application.mcpHttpRoutes(
    handler: McpProtocolHandler,
    jwtValidator: (String) -> Boolean,
) {
    routing {
        get("/healthz") {
            call.respond(HealthStatus(status = "ok"))
        }
        route("/mcp") {
            post {
                val authHeader = call.request.headers[HttpHeaders.Authorization]
                val token = authHeader?.removePrefix("Bearer ")
                if (token == null || !jwtValidator(token)) {
                    call.response.headers.append(HttpHeaders.WWWAuthenticate, """Bearer resource_metadata="/.well-known/oauth-protected-resource"""")
                    call.respondText(
                        """{"error":{"code":"unauthorized","message":"A valid bearer token is required"}}""",
                        io.ktor.http.ContentType.Application.Json,
                        HttpStatusCode.Unauthorized,
                    )
                    return@post
                }
                val sessionId = call.request.headers["Mcp-Session-Id"] ?: UUID.randomUUID().toString()
                call.response.headers.append("Mcp-Session-Id", sessionId)
                val body = call.receiveText()
                val response = handler.handle(body, token)
                call.respond(response)
            }
        }
    }
}
