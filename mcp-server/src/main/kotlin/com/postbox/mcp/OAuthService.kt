package com.postbox.mcp

import com.auth0.jwt.JWT
import com.auth0.jwt.algorithms.Algorithm
import kotlinx.serialization.Serializable
import java.security.MessageDigest
import java.security.SecureRandom
import java.time.Instant
import java.util.Base64
import java.util.UUID
import kotlin.time.Duration.Companion.hours

@Serializable
data class RegisteredClient(
    val clientId: String,
    val clientSecret: String? = null,
    val redirectUris: List<String>,
    val createdAt: String,
)

@Serializable
data class PendingAuthCode(
    val code: String,
    val clientId: String,
    val redirectUri: String,
    val codeChallenge: String,
    val userId: String,
    val expiresAt: Long,
)

@Serializable
data class IssuedRefreshToken(
    val token: String,
    val clientId: String,
    val userId: String,
    val expiresAt: Long,
)

class OAuthService(
    private val jwtSecret: String,
    private val restClient: PostboxRestClient,
    private val accessTokenTtlHours: Long = 24,
    private val refreshTokenTtlHours: Long = 24 * 30,
) {
    private val algorithm = Algorithm.HMAC256(jwtSecret)
    private val clients = mutableMapOf<String, RegisteredClient>()
    private val authCodes = mutableMapOf<String, PendingAuthCode>()
    private val refreshTokens = mutableMapOf<String, IssuedRefreshToken>()
    private val secureRandom = SecureRandom()

    fun registerClient(redirectUris: List<String>): RegisteredClient {
        val client = RegisteredClient(
            clientId = UUID.randomUUID().toString(),
            clientSecret = randomToken(),
            redirectUris = redirectUris,
            createdAt = Instant.now().toString(),
        )
        clients[client.clientId] = client
        return client
    }

    fun getClient(clientId: String): RegisteredClient? = clients[clientId]

    fun createAuthCode(clientId: String, redirectUri: String, codeChallenge: String, userId: String): PendingAuthCode {
        val code = PendingAuthCode(
            code = randomToken(),
            clientId = clientId,
            redirectUri = redirectUri,
            codeChallenge = codeChallenge,
            userId = userId,
            expiresAt = Instant.now().plusSeconds(600).epochSecond,
        )
        authCodes[code.code] = code
        return code
    }

    suspend fun verifyCredentials(email: String, password: String): String? {
        return try {
            val resp = restClient.login(email, password)
            val decoded = JWT.decode(resp.token)
            decoded.subject
        } catch (_: Exception) {
            null
        }
    }

    fun exchangeCode(code: String, codeVerifier: String, clientId: String): Pair<String, String>? {
        val pending = authCodes.remove(code) ?: return null
        if (pending.clientId != clientId) return null
        if (pending.expiresAt < Instant.now().epochSecond) return null
        if (!verifyPkce(pending.codeChallenge, codeVerifier)) return null
        val accessToken = issueAccessToken(pending.userId)
        val refreshToken = IssuedRefreshToken(
            token = randomToken(),
            clientId = clientId,
            userId = pending.userId,
            expiresAt = Instant.now().plusSeconds(refreshTokenTtlHours * 3600).epochSecond,
        )
        refreshTokens[refreshToken.token] = refreshToken
        return Pair(accessToken, refreshToken.token)
    }

    fun refresh(refreshToken: String, clientId: String): Pair<String, String>? {
        val stored = refreshTokens[refreshToken] ?: return null
        if (stored.clientId != clientId) return null
        if (stored.expiresAt < Instant.now().epochSecond) return null
        val accessToken = issueAccessToken(stored.userId)
        return Pair(accessToken, refreshToken)
    }

    fun issueAccessToken(userId: String): String {
        val now = Instant.now()
        return JWT.create()
            .withSubject(userId)
            .withIssuedAt(now)
            .withExpiresAt(now.plusSeconds(accessTokenTtlHours * 3600))
            .sign(algorithm)
    }

    fun verifyAccessToken(token: String): String? {
        return try {
            JWT.require(algorithm).build().verify(token).subject
        } catch (_: Exception) {
            null
        }
    }

    private fun verifyPkce(challenge: String, verifier: String): Boolean {
        val digest = MessageDigest.getInstance("SHA-256").digest(verifier.toByteArray())
        val computed = Base64.getUrlEncoder().withoutPadding().encodeToString(digest)
        return computed == challenge
    }

    private fun randomToken(): String {
        val bytes = ByteArray(32)
        secureRandom.nextBytes(bytes)
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes)
    }
}
