package com.example.petu.feature.investments.domain.parsing

/**
 * Canonicalizes a raw scheme name/ticker so it reliably matches an existing
 * [com.example.petu.feature.investments.data.model.Instrument.identifier] regardless
 * of incidental plan/option wording - e.g. "HDFC Flexicap Fund - Direct Plan - Growth"
 * and "HDFC Flexicap Fund(Direct-Growth)" should both normalize close enough to match
 * one instrument. Mirrors finance's
 * [com.example.petu.feature.finance.domain.parsing.MerchantNormalizer] shape.
 */
object InstrumentNameNormalizer {

    /** Longer/more-specific phrases first, so e.g. "DIRECT PLAN" strips before a lone "DIRECT" would. */
    private val trailingNoiseTokens = listOf(
        "REGULAR PLAN",
        "DIRECT PLAN",
        "GROWTH OPTION",
        "IDCW OPTION",
        "DIRECT",
        "REGULAR",
        "GROWTH",
        "IDCW",
        "FUND",
        "PLAN",
    )

    fun normalize(raw: String): String {
        var value = raw.uppercase()
            .replace(Regex("[^A-Z0-9 ]"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()

        var strippedSomething = true
        while (strippedSomething) {
            strippedSomething = false
            for (token in trailingNoiseTokens) {
                val suffix = " $token"
                if (value.length > suffix.length && value.endsWith(suffix)) {
                    value = value.removeSuffix(suffix).trim()
                    strippedSomething = true
                }
            }
        }
        return value
    }
}
