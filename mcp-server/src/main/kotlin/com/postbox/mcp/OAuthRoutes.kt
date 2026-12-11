package com.postbox.mcp

import io.ktor.http.ContentType
import io.ktor.http.HttpStatusCode
import io.ktor.server.application.Application
import io.ktor.server.request.receiveParameters
import io.ktor.server.request.receiveText
import io.ktor.server.response.respond
import io.ktor.server.response.respondRedirect
import io.ktor.server.response.respondText
import io.ktor.server.routing.get
import io.ktor.server.routing.post
import io.ktor.server.routing.route
import io.ktor.server.routing.routing
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.time.Instant

fun Application.oauthRoutes(oauth: OAuthService, baseUrl: String) {
    val json = Json { ignoreUnknownKeys = true }
    routing {
        route("/.well-known") {
            get("oauth-authorization-server") {
                call.respond(buildJsonObject {
                    put("issuer", JsonPrimitive(baseUrl))
                    put("authorization_endpoint", JsonPrimitive("$baseUrl/oauth/authorize"))
                    put("token_endpoint", JsonPrimitive("$baseUrl/oauth/token"))
                    put("registration_endpoint", JsonPrimitive("$baseUrl/oauth/register"))
                    put("response_types_supported", JsonArray(listOf(JsonPrimitive("code"))))
                    put("grant_types_supported", JsonArray(listOf(
                        JsonPrimitive("authorization_code"),
                        JsonPrimitive("refresh_token"),
                    )))
                    put("code_challenge_methods_supported", JsonArray(listOf(JsonPrimitive("S256"))))
                    put("token_endpoint_auth_methods_supported", JsonArray(listOf(JsonPrimitive("none"), JsonPrimitive("client_secret_post"))))
                })
            }
            get("oauth-protected-resource") {
                call.respond(buildJsonObject {
                    put("resource", JsonPrimitive("$baseUrl/mcp"))
                    put("authorization_servers", JsonArray(listOf(JsonPrimitive(baseUrl))))
                })
            }
        }
        route("/oauth") {
            get("authorize") {
                val clientId = call.request.queryParameters["client_id"] ?: run {
                    call.respondText("Missing client_id", ContentType.Text.Plain, HttpStatusCode.BadRequest)
                    return@get
                }
                val redirectUri = call.request.queryParameters["redirect_uri"] ?: run {
                    call.respondText("Missing redirect_uri", ContentType.Text.Plain, HttpStatusCode.BadRequest)
                    return@get
                }
                val codeChallenge = call.request.queryParameters["code_challenge"] ?: run {
                    call.respondText("Missing code_challenge (PKCE required)", ContentType.Text.Plain, HttpStatusCode.BadRequest)
                    return@get
                }
                val client = oauth.getClient(clientId) ?: run {
                    call.respondText("Unknown client", ContentType.Text.Plain, HttpStatusCode.BadRequest)
                    return@get
                }
                if (redirectUri !in client.redirectUris) {
                    call.respondText("Invalid redirect_uri", ContentType.Text.Plain, HttpStatusCode.BadRequest)
                    return@get
                }
                val html = """
                    <html><body>
                    <h1>postbox MCP — authorize</h1>
                    <form method="POST" action="/oauth/authorize">
                        <input type="hidden" name="client_id" value="$clientId">
                        <input type="hidden" name="redirect_uri" value="$redirectUri">
                        <input type="hidden" name="code_challenge" value="$codeChallenge">
                        <input type="email" name="email" placeholder="Email" required>
                        <input type="password" name="password" placeholder="Password" required>
                        <button type="submit">Log in and authorize</button>
                    </form>
                    </body></html>
                """.trimIndent()
                call.respondText(html, ContentType.Text.Html)
            }
            post("authorize") {
                val params = call.receiveParameters()
                val clientId = params["client_id"] ?: ""
                val redirectUri = params["redirect_uri"] ?: ""
                val codeChallenge = params["code_challenge"] ?: ""
                val email = params["email"] ?: ""
                val password = params["password"] ?: ""
                val userId = oauth.verifyCredentials(email, password)
                if (userId == null) {
                    call.respondText("Invalid credentials", ContentType.Text.Plain, HttpStatusCode.Unauthorized)
                    return@post
                }
                val authCode = oauth.createAuthCode(clientId, redirectUri, codeChallenge, userId)
                val sep = if (redirectUri.contains("?")) "&" else "?"
                call.respondRedirect("$redirectUri${sep}code=${authCode.code}")
            }
            post("token") {
                val params = call.receiveParameters()
                val grantType = params["grant_type"] ?: ""
                val clientId = params["client_id"] ?: ""
                when (grantType) {
                    "authorization_code" -> {
                        val code = params["code"] ?: ""
                        val verifier = params["code_verifier"] ?: ""
                        val result = oauth.exchangeCode(code, verifier, clientId)
                        if (result == null) {
                            call.respondText("""{"error":"invalid_grant"}""", ContentType.Application.Json, HttpStatusCode.BadRequest)
                            return@post
                        }
                        call.respond(buildJsonObject {
                            put("access_token", JsonPrimitive(result.first))
                            put("token_type", JsonPrimitive("Bearer"))
                            put("expires_in", JsonPrimitive(24 * 3600))
                            put("refresh_token", JsonPrimitive(result.second))
                        })
                    }
                    "refresh_token" -> {
                        val refreshToken = params["refresh_token"] ?: ""
                        val result = oauth.refresh(refreshToken, clientId)
                        if (result == null) {
                            call.respondText("""{"error":"invalid_grant"}""", ContentType.Application.Json, HttpStatusCode.BadRequest)
                            return@post
                        }
                        call.respond(buildJsonObject {
                            put("access_token", JsonPrimitive(result.first))
                            put("token_type", JsonPrimitive("Bearer"))
                            put("expires_in", JsonPrimitive(24 * 3600))
                            put("refresh_token", JsonPrimitive(result.second))
                        })
                    }
                    else -> {
                        call.respondText("""{"error":"unsupported_grant_type"}""", ContentType.Application.Json, HttpStatusCode.BadRequest)
                    }
                }
            }
            post("register") {
                val body = call.receiveText()
                val parsed = try { json.parseToJsonElement(body).jsonObject } catch (_: Exception) {
                    call.respondText("""{"error":"invalid_client_metadata"}""", ContentType.Application.Json, HttpStatusCode.BadRequest)
                    return@post
                }
                val redirectUris = (parsed["redirect_uris"] as? JsonArray)?.map { it.jsonPrimitive.content } ?: emptyList()
                if (redirectUris.isEmpty()) {
                    call.respondText("""{"error":"invalid_client_metadata","error_description":"redirect_uris required"}""", ContentType.Application.Json, HttpStatusCode.BadRequest)
                    return@post
                }
                val client = oauth.registerClient(redirectUris)
                call.respond(HttpStatusCode.Created, buildJsonObject {
                    put("client_id", JsonPrimitive(client.clientId))
                    put("client_secret", JsonPrimitive(client.clientSecret))
                    put("redirect_uris", JsonArray(redirectUris.map { JsonPrimitive(it) }))
                    put("client_id_issued_at", JsonPrimitive(Instant.now().epochSecond))
                })
            }
        }
    }
}
