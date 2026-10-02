package com.example.petu.feature.finance.domain.currency

import com.example.petu.core.network.createHttpClient
import io.ktor.client.call.body
import io.ktor.client.request.get
import java.time.LocalDate
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.serialization.Serializable
import kotlin.math.roundToLong

interface CurrencyConverter {
    /** Converts source minor units (cents, etc.) to INR paise using the latest official-source rate. */
    suspend fun toInr(amountMinor: Long, sourceCurrency: String, date: LocalDate? = null): Long?
}

@Serializable
private data class FrankfurterRate(
    val date: String,
    val base: String,
    val quote: String,
    val rate: Double,
)

@Singleton
class FrankfurterCurrencyConverter @Inject constructor() : CurrencyConverter {
    private val client = createHttpClient()

    override suspend fun toInr(amountMinor: Long, sourceCurrency: String, date: LocalDate?): Long? {
        val source = sourceCurrency.uppercase()
        if (source == "INR") return amountMinor
        if (!Regex("[A-Z]{3}").matches(source) || amountMinor <= 0) return null
        return runCatching {
            val dateQuery = date?.let { "?date=$it" }.orEmpty()
            val response: FrankfurterRate =
                client.get("https://api.frankfurter.dev/v2/rate/$source/INR$dateQuery").body()
            (amountMinor.toDouble() * response.rate).roundToLong().takeIf { it > 0 }
        }.getOrNull()
    }
}
