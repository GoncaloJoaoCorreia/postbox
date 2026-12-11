package com.postbox.mcp

import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.engine.cio.CIO
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.request.bearerAuth
import io.ktor.client.request.get
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.HttpStatusCode
import io.ktor.http.contentType
import io.ktor.serialization.kotlinx.json.json
import kotlinx.serialization.json.Json

class PostboxApiException(
    val status: HttpStatusCode,
    val code: String,
    message: String,
) : Exception(message)

class PostboxRestClient(
    private val config: McpConfig,
    private val httpClient: HttpClient = HttpClient(CIO) {
        install(ContentNegotiation) {
            json(Json { ignoreUnknownKeys = true })
        }
    },
) {
    suspend fun listParcels(token: String): List<ParcelDto> {
        val response = httpClient.get("${config.postboxBaseUrl}/api/v1/parcels") {
            bearerAuth(token)
        }
        return response.parse { it.body<List<ParcelDto>>() }
    }

    suspend fun createParcel(token: String, request: CreateParcelRequestDto): ParcelDto {
        val response = httpClient.post("${config.postboxBaseUrl}/api/v1/parcels") {
            bearerAuth(token)
            contentType(ContentType.Application.Json)
            setBody(request)
        }
        return response.parse { it.body<ParcelDto>() }
    }

    suspend fun detectCarrier(token: String, request: DetectRequestDto): DetectResponseDto {
        val response = httpClient.post("${config.postboxBaseUrl}/api/v1/parcels/detect") {
            bearerAuth(token)
            contentType(ContentType.Application.Json)
            setBody(request)
        }
        return response.parse { it.body<DetectResponseDto>() }
    }

    suspend fun getParcel(token: String, id: String): ParcelDto {
        val response = httpClient.get("${config.postboxBaseUrl}/api/v1/parcels/$id") {
            bearerAuth(token)
        }
        return response.parse { it.body<ParcelDto>() }
    }

    suspend fun getParcelEvents(token: String, id: String): List<ParcelEventDto> {
        val response = httpClient.get("${config.postboxBaseUrl}/api/v1/parcels/$id/events") {
            bearerAuth(token)
        }
        return response.parse { it.body<List<ParcelEventDto>>() }
    }

    suspend fun refreshParcel(token: String, id: String): ParcelDto {
        val response = httpClient.post("${config.postboxBaseUrl}/api/v1/parcels/$id/refresh") {
            bearerAuth(token)
        }
        return response.parse { it.body<ParcelDto>() }
    }

    suspend fun login(email: String, password: String): LoginResponseDto {
        val response = httpClient.post("${config.postboxBaseUrl}/api/v1/auth/login") {
            contentType(ContentType.Application.Json)
            setBody(LoginRequestDto(email, password))
        }
        return response.parse { it.body<LoginResponseDto>() }
    }

    private suspend fun <T> HttpResponse.parse(block: suspend (HttpResponse) -> T): T {
        if (status == HttpStatusCode.OK || status == HttpStatusCode.Created) {
            return block(this)
        }
        val body = bodyAsText()
        val error = try {
            Json.decodeFromString<ErrorResponseDto>(body).error
        } catch (_: Exception) {
            ApiErrorDto(code = "unknown", message = body)
        }
        throw PostboxApiException(status, error.code, error.message)
    }
}
