package com.mrperfectlyfine.petu.feature.finance.domain.currency

import com.mrperfectlyfine.petu.core.network.createHttpClient
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.request.get
import io.ktor.http.isSuccess
import java.math.BigDecimal
import java.math.RoundingMode
import java.time.LocalDate
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.coroutines.CancellationException

interface CurrencyConverter {
    /** Converts source minor units (cents, etc.) to INR paise using the latest official-source rate. */
    suspend fun toInr(amountMinor: Long, sourceCurrency: String, date: LocalDate? = null): Long?
}

@Serializable
private data class FrankfurterRate(
    val date: String,
    val base: String,
    val quote: String,
    val rate: JsonPrimitive,
)

@Singleton
class FrankfurterCurrencyConverter internal constructor(private val client: HttpClient) : CurrencyConverter {
    @Inject constructor() : this(createHttpClient())

    override suspend fun toInr(amountMinor: Long, sourceCurrency: String, date: LocalDate?): Long? {
        val source = sourceCurrency.uppercase()
        if (amountMinor <= 0) return null
        if (source == "INR") return amountMinor
        if (!Regex("[A-Z]{3}").matches(source)) return null
        return try {
            val dateQuery = date?.let { "?date=$it" }.orEmpty()
            val response = client.get("https://api.frankfurter.dev/v2/rate/$source/INR$dateQuery")
            if (!response.status.isSuccess()) return null
            val quote = response.body<FrankfurterRate>()
            if (quote.base != source || quote.quote != "INR" || quote.rate.isString) return null
            val rate = quote.rate.content.toBigDecimalOrNull()?.takeIf { it.signum() > 0 } ?: return null
            val converted = BigDecimal.valueOf(amountMinor).multiply(rate)
            // Bound before rounding so extreme exponent rates cannot allocate huge powers of ten.
            val halfMinor = BigDecimal("0.5")
            if (converted < halfMinor || converted >= BigDecimal.valueOf(Long.MAX_VALUE).add(halfMinor)) return null
            converted.setScale(0, RoundingMode.HALF_UP).longValueExact()
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            null
        }
    }
}
