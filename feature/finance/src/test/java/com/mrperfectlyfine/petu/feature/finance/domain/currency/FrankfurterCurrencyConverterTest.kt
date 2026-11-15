package com.mrperfectlyfine.petu.feature.finance.domain.currency

import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.request.HttpRequestData
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import io.ktor.http.content.OutgoingContent
import io.ktor.http.headersOf
import io.ktor.serialization.kotlinx.json.json
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.time.LocalDate

class FrankfurterCurrencyConverterTest {
    private val clients = mutableListOf<HttpClient>()

    @After fun close() = clients.forEach { it.close() }

    private fun rate(value: String = "1", base: String = "USD", quote: String = "INR") =
        """{"date":"2026-09-24","base":"$base","quote":"$quote","rate":$value}"""

    private fun converter(
        body: String,
        status: HttpStatusCode = HttpStatusCode.OK,
        onRequest: (HttpRequestData) -> Unit = {},
    ): FrankfurterCurrencyConverter {
        val client = HttpClient(MockEngine { request ->
            onRequest(request)
            respond(body, status, headersOf(HttpHeaders.ContentType, "application/json"))
        }) { install(ContentNegotiation) { json(Json { ignoreUnknownKeys = true }) } }
        clients += client
        return FrankfurterCurrencyConverter(client)
    }

    @Test fun `lookup sends only currency pair and date and rounds to a minor unit`() = runBlocking {
        var calls = 0
        val converter = converter(rate("65.2", base = "SGD")) { request ->
            calls++
            assertEquals(HttpMethod.Get, request.method)
            assertEquals("https://api.frankfurter.dev/v2/rate/SGD/INR?date=2026-09-24", request.url.toString())
            assertTrue(request.body is OutgoingContent.NoContent)
            assertNull(request.headers[HttpHeaders.Authorization])
        }
        assertEquals(8_998L, converter.toInr(138, "SGD", LocalDate.of(2026, 9, 24)))
        assertEquals(1, calls)
    }

    @Test fun `large valid conversions preserve paise and half units round up`() = runBlocking {
        val exact = converter(rate())
        assertEquals(9_007_199_254_740_991L, exact.toInr(9_007_199_254_740_991, "USD"))
        assertEquals(Long.MAX_VALUE, exact.toInr(Long.MAX_VALUE, "USD"))
        val half = converter(rate("0.5"))
        assertEquals(1L, half.toInr(1, "USD"))
        assertEquals(4_611_686_018_427_387_904L, half.toInr(Long.MAX_VALUE, "USD"))
    }

    @Test fun `overflow tiny and malformed rates return no converted amount`() = runBlocking {
        for (value in listOf("2", "0", "-1", "1e100000", "1e-100000", "\"85\"", "true", "null", "{}", "[]")) {
            var calls = 0
            assertNull(value, converter(rate(value)) { calls++ }.toInr(Long.MAX_VALUE, "USD"))
            assertEquals(value, 1, calls)
        }
    }

    @Test fun `wrong currency and failed responses cannot supply a rate or trigger a retry`() = runBlocking {
        for ((body, status) in listOf(
            rate(base = "EUR") to HttpStatusCode.OK,
            rate(quote = "USD") to HttpStatusCode.OK,
            rate() to HttpStatusCode.InternalServerError,
            "{" to HttpStatusCode.OK,
        )) {
            var calls = 0
            assertNull(converter(body, status) { calls++ }.toInr(100, "USD"))
            assertEquals(1, calls)
        }
    }

    @Test fun `cancellation propagates without another request`() = runBlocking {
        var calls = 0
        val client = HttpClient(MockEngine {
            calls++
            throw CancellationException("Synthetic cancellation")
        }).also { clients += it }
        try {
            FrankfurterCurrencyConverter(client).toInr(100, "USD")
            fail("Cancellation was swallowed")
        } catch (_: CancellationException) {
            assertEquals(1, calls)
        }
    }

    @Test fun `INR and invalid inputs never make a network request`() = runBlocking {
        val converter = converter(rate()) { fail("Unexpected network request") }
        assertEquals(123L, converter.toInr(123, "inr"))
        assertNull(converter.toInr(-1, "INR"))
        assertNull(converter.toInr(0, "USD"))
        assertNull(converter.toInr(100, "US/D"))
    }
}
