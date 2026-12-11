package com.postbox.api

import io.ktor.client.HttpClient
import io.ktor.client.engine.cio.CIO
import io.ktor.client.request.get
import io.ktor.client.statement.HttpResponse
import io.ktor.http.HttpStatusCode
import io.ktor.server.response.respondText
import io.ktor.server.routing.Route
import io.ktor.server.routing.get
import io.ktor.server.routing.route
import io.ktor.http.ContentType

fun Route.mcpHealthRoute(mcpBaseUrl: String?) {
    route("/mcp") {
        get("/health") {
            if (mcpBaseUrl == null) {
                call.respondText("""{"status":"unconfigured"}""", ContentType.Application.Json)
                return@get
            }
            try {
                val client = HttpClient(CIO)
                val response: HttpResponse = client.get("$mcpBaseUrl/healthz")
                client.close()
                val status = if (response.status == HttpStatusCode.OK) "up" else "down"
                call.respondText("""{"status":"$status"}""", ContentType.Application.Json)
            } catch (_: Exception) {
                call.respondText("""{"status":"down"}""", ContentType.Application.Json)
            }
        }
    }
}
