package com.example.petu.feature.finance.domain.split

import java.math.BigInteger

data class SplitAmounts(
    val selfAmountMinor: Long,
    val peerAmountsMinor: List<Long>,
)

fun allocateWeightedAmounts(totalMinor: Long, weights: List<Int>): List<Long> {
    require(totalMinor > 0)
    require(weights.size in 2..8)
    require(weights.all { it > 0 })
    val denominator = BigInteger.valueOf(weights.sum().toLong())
    val total = BigInteger.valueOf(totalMinor)
    val parts = weights.map { weight ->
        total.multiply(BigInteger.valueOf(weight.toLong())).divideAndRemainder(denominator)
    }
    val result = parts.map { it[0].longValueExact() }.toMutableList()
    var remainder = totalMinor - result.sum()
    val order = parts.indices.sortedWith(compareByDescending<Int> { parts[it][1] }.thenBy { it })
    var cursor = 0
    while (remainder > 0) {
        result[order[cursor % order.size]] += 1
        remainder--
        cursor++
    }
    require(result.all { it > 0 })
    return result
}

fun allocateSplitAmounts(totalMinor: Long, selfPercent: Int, peerPercents: List<Int>): SplitAmounts {
    val weights = listOf(selfPercent) + peerPercents
    require(weights.sum() == 100)
    val values = allocateWeightedAmounts(totalMinor, weights)
    return SplitAmounts(values.first(), values.drop(1))
}

fun equalSplitAmounts(totalMinor: Long, participantCount: Int): List<Long> =
    allocateWeightedAmounts(totalMinor, List(participantCount) { 1 })

fun equalSplitPercentages(participantCount: Int): List<Int> {
    require(participantCount > 0)
    val base = 100 / participantCount
    val remainder = 100 % participantCount
    return List(participantCount) { index -> base + if (index < remainder) 1 else 0 }
}
