package com.mrperfectlyfine.petu.feature.finance.ui.home

import java.math.BigDecimal
import java.text.NumberFormat
import java.util.Locale

/** Preserve paise in split shares; never silently display ₹169.60 as ₹169. */
fun formatMinorAsRupees(amountMinor: Long): String {
    val formatter = NumberFormat.getNumberInstance(Locale.forLanguageTag("en-IN")).apply {
        minimumFractionDigits = if (amountMinor % 100L == 0L) 0 else 2
        maximumFractionDigits = 2
    }
    return "₹" + formatter.format(BigDecimal.valueOf(amountMinor, 2))
}
