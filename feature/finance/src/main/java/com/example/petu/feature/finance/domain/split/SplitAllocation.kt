package com.example.petu.feature.finance.domain.split

import java.math.BigInteger

data class SplitAmounts(
    val selfAmountMinor: Long,
    val peerAmountsMinor: List<Long>,
)

/** Largest-remainder allocation. Every paise is retained, including for thirds. */
fun allocateWeightedAmounts(totalMinor: Long, weights: List<Int>): List<Long> {
    require(totalMinor > 0)
    require(weights.size in 2..8)
    require(weights.all { it > 0 })
    // Sum in Long: up to eight positive Int weights must not overflow an Int.
    val denominator = BigInteger.valueOf(weights.sumOf { it.toLong() })
    val total = BigInteger.valueOf(totalMinor)
    val parts = weights.map { weight ->
        total.multiply(BigInteger.valueOf(weight.toLong())).divideAndRemainder(denominator)
    }
    val result = parts.map { part ->
        // Each non-negative quotient is <= totalMinor, so conversion is exact.
        // BigInteger.longValueExact() is API 31; Petu also supports API 29 and 30.
        check(part[0].signum() >= 0 && part[0] <= total)
        part[0].toLong()
    }.toMutableList()
    val remainder = (totalMinor - result.sum()).toInt()
    val order = parts.indices.sortedWith(compareByDescending<Int> { parts[it][1] }.thenBy { it })
    repeat(remainder) { index -> result[order[index]] += 1L }
    require(result.all { it > 0 }) { "The amount is too small for these shares." }
    return result
}

fun allocateSplitAmounts(totalMinor: Long, selfPercent: Int, peerPercents: List<Int>): SplitAmounts {
    val weights = listOf(selfPercent) + peerPercents
    require(weights.all { it in 1..100 } && weights.sum() == 100)
    val values = allocateWeightedAmounts(totalMinor, weights)
    return SplitAmounts(values.first(), values.drop(1))
}

fun equalSplitAmounts(totalMinor: Long, participantCount: Int): List<Long> {
    require(participantCount in 2..8)
    return allocateWeightedAmounts(totalMinor, List(participantCount) { 1 })
}

/** Initial percentages for the custom editor; equal money splits use equal weights. */
fun equalSplitPercentages(participantCount: Int): List<Int> {
    require(participantCount in 1..8)
    val base = 100 / participantCount
    val remainder = 100 % participantCount
    return List(participantCount) { index -> base + if (index < remainder) 1 else 0 }
}
