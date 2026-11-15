package com.mrperfectlyfine.petu.core.network

import io.ktor.client.HttpClient
import io.ktor.client.engine.cio.CIO
import io.ktor.client.plugins.DefaultRequest.DefaultRequestBuilder
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.plugins.defaultRequest
import io.ktor.serialization.kotlinx.json.json
import kotlinx.serialization.json.Json

data class HttpClientTimeouts(
    val connectTimeoutMillis: Long? = null,
    val requestTimeoutMillis: Long? = null,
    val socketTimeoutMillis: Long? = null,
)

fun createHttpClient(
    timeouts: HttpClientTimeouts = HttpClientTimeouts(),
    json: Json = Json { ignoreUnknownKeys = true },
    configureRequest: DefaultRequestBuilder.() -> Unit = {},
): HttpClient = HttpClient(CIO) {
    install(HttpTimeout) {
        timeouts.connectTimeoutMillis?.let { connectTimeoutMillis = it }
        timeouts.requestTimeoutMillis?.let { requestTimeoutMillis = it }
        timeouts.socketTimeoutMillis?.let { socketTimeoutMillis = it }
    }
    install(ContentNegotiation) { json(json) }
    defaultRequest(configureRequest)
}
