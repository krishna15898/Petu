package com.mrperfectlyfine.petu.feature.finance.ui.home

import java.math.BigDecimal
import java.math.BigInteger
import java.text.NumberFormat
import java.util.Locale

/** Preserve paise in split shares; never silently display ₹169.60 as ₹169. */
fun formatMinorAsRupees(amountMinor: Long): String = formatMinorAsRupees(BigInteger.valueOf(amountMinor))

internal fun formatMinorAsRupees(amountMinor: BigInteger): String {
    val formatter = NumberFormat.getNumberInstance(Locale.forLanguageTag("en-IN")).apply {
        minimumFractionDigits = if (amountMinor.remainder(BigInteger.valueOf(100)) == BigInteger.ZERO) 0 else 2
        maximumFractionDigits = 2
    }
    return "₹" + formatter.format(BigDecimal(amountMinor, 2))
}
