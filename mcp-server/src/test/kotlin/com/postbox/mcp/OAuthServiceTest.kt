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
import java.security.MessageDigest
import java.util.Base64
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class OAuthServiceTest {

    private val jsonHeaders = headersOf(HttpHeaders.ContentType, ContentType.Application.Json.toString())

    private fun oauthWithLoginSucceeds(): OAuthService {
        val mockClient = HttpClient(MockEngine {
            respond(
                """{"token":""" + "\"" + """eyJhbGciOiJIUzI1NiJ9.eyJzdWIiOiJ1c2VyMSJ9.sig""" + "\"" + """}""",
                HttpStatusCode.OK,
                jsonHeaders,
            )
        }) {
            install(ContentNegotiation) { json(Json { ignoreUnknownKeys = true }) }
        }
        return OAuthService("test-secret", PostboxRestClient(McpConfig(postboxBaseUrl = "http://test.local"), mockClient))
    }

    private fun s256(verifier: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(verifier.toByteArray())
        return Base64.getUrlEncoder().withoutPadding().encodeToString(digest)
    }

    @Test
    fun registerClientCreatesClient() {
        val oauth = oauthWithLoginSucceeds()
        val client = oauth.registerClient(listOf("http://localhost/callback"))
        assertNotNull(oauth.getClient(client.clientId))
        assertEquals(listOf("http://localhost/callback"), client.redirectUris)
    }

    @Test
    fun pkceCodeExchangeSucceeds() = runTest {
        val oauth = oauthWithLoginSucceeds()
        val client = oauth.registerClient(listOf("http://localhost/cb"))
        val verifier = "test-verifier-12345"
        val challenge = s256(verifier)
        val authCode = oauth.createAuthCode(client.clientId, "http://localhost/cb", challenge, "user1")
        val result = oauth.exchangeCode(authCode.code, verifier, client.clientId)
        assertNotNull(result)
        assertNotNull(oauth.verifyAccessToken(result!!.first))
        assertEquals("user1", oauth.verifyAccessToken(result.first))
    }

    @Test
    fun pkceWrongVerifierFails() = runTest {
        val oauth = oauthWithLoginSucceeds()
        val client = oauth.registerClient(listOf("http://localhost/cb"))
        val authCode = oauth.createAuthCode(client.clientId, "http://localhost/cb", s256("correct"), "user1")
        val result = oauth.exchangeCode(authCode.code, "wrong", client.clientId)
        assertNull(result)
    }

    @Test
    fun refreshTokenGrantsNewAccessToken() = runTest {
        val oauth = oauthWithLoginSucceeds()
        val client = oauth.registerClient(listOf("http://localhost/cb"))
        val authCode = oauth.createAuthCode(client.clientId, "http://localhost/cb", s256("v"), "user1")
        val result = oauth.exchangeCode(authCode.code, "v", client.clientId)!!
        val refreshed = oauth.refresh(result.second, client.clientId)
        assertNotNull(refreshed)
        assertEquals("user1", oauth.verifyAccessToken(refreshed!!.first))
    }

    @Test
    fun invalidTokenRejected() {
        val oauth = oauthWithLoginSucceeds()
        assertNull(oauth.verifyAccessToken("not-a-jwt"))
        assertTrue(oauth.issueAccessToken("u1").isNotBlank())
    }
}
