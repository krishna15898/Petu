package com.mrperfectlyfine.petu.feature.finance.ui.editor

import java.math.BigDecimal
import java.math.BigInteger

internal fun parseSplitAmountMinor(raw: String): Long? = runCatching {
    val value = raw.trim()
    require(value.length in 1..24 && Regex("[0-9]+(?:\\.[0-9]{0,2})?").matches(value))
    BigDecimal(value).movePointRight(2).longValueExact().takeIf { it >= 0 }
}.getOrNull()

internal fun formatSplitAmountMinor(amountMinor: Long): String =
    BigDecimal.valueOf(amountMinor, 2).stripTrailingZeros().toPlainString()

/** The last included person receives the remainder; excluded rows never consume it. */
internal fun splitEditorAmounts(total: Long, included: List<Boolean>, texts: List<String>): List<Long>? {
    val last = included.indexOfLast { it }
    if (total <= 0 || last == -1 || texts.size != included.size) return null
    var remaining = total
    val amounts = MutableList(included.size) { 0L }
    included.indices.filter { included[it] && it != last }.forEach { index ->
        val amount = parseSplitAmountMinor(texts[index]) ?: return null
        if (amount > remaining) return null
        amounts[index] = amount
        remaining -= amount
    }
    amounts[last] = remaining
    return amounts
}

internal fun splitEditorPercents(included: List<Boolean>, texts: List<String>): List<Int>? {
    if (included.none { it } || texts.size != included.size) return null
    val values = included.indices.map { index ->
        if (!included[index]) 0 else texts[index].toIntOrNull()?.takeIf { it in 0..100 } ?: return null
    }
    return values.takeIf { it.sum() == 100 }
}

/** Derive a total of 100 without inventing a percentage for a zero share. */
internal fun splitEditorInitialPercents(amounts: List<Long>, total: Long): List<Int> {
    val denominator = BigInteger.valueOf(total)
    val parts = amounts.map { BigInteger.valueOf(it).multiply(BigInteger.valueOf(100)).divideAndRemainder(denominator) }
    val values = parts.map { it[0].toInt() }.toMutableList()
    val order = parts.indices.sortedWith(compareByDescending<Int> { parts[it][1] }.thenBy { it })
    repeat(100 - values.sum()) { values[order[it]] += 1 }
    return values
}
