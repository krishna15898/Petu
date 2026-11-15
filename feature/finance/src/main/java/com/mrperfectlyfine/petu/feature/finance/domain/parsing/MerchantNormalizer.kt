package com.mrperfectlyfine.petu.feature.finance.domain.parsing

/**
 * Canonicalizes a raw merchant/counterparty string so it reliably hits the
 * CategoryRule dictionary regardless of incidental formatting differences - e.g.
 * "Uber *Trip", "UBER   INDIA" and "Uber India Systems Private Limited" should all
 * normalize close enough to match a single "UBER" rule (IngestPipeline's categorizer
 * additionally falls back to a contains-match for cases this doesn't fully collapse).
 */
object MerchantNormalizer {

    /** Longer/more-specific phrases first, so e.g. "PRIVATE LIMITED" strips before a lone "LIMITED" would. */
    private val trailingNoiseTokens = listOf(
        "PRIVATE LIMITED",
        "PVT LTD",
        "LIMITED",
        "LTD",
        "SYSTEMS",
        "TECHNOLOGIES",
        "INDIA",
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
