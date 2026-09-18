package com.example.petu.feature.finance.domain.split

/**
 * Splits integer paise without losing or inventing money. Percentages must add to 100;
 * leftover paise from integer division are assigned by largest remainder.
 */
data class SplitAmounts(
    val selfAmountMinor: Long,
    val peerAmountsMinor: List<Long>,
)

fun allocateSplitAmounts(
    totalMinor: Long,
    selfPercent: Int,
    peerPercents: List<Int>,
): SplitAmounts {
    require(totalMinor > 0)
    val percents = listOf(selfPercent) + peerPercents
    require(percents.isNotEmpty() && percents.all { it > 0 } && percents.sum() == 100)

    val base = percents.map { percent -> (totalMinor * percent) / 100L }.toMutableList()
    var remainder = totalMinor - base.sum()

    val order = percents.indices.sortedWith(
        compareByDescending<Int> { index -> (totalMinor * percents[index]) % 100L }
            .thenBy { it },
    )
    var cursor = 0
    while (remainder > 0) {
        base[order[cursor % order.size]] += 1
        remainder--
        cursor++
    }

    return SplitAmounts(
        selfAmountMinor = base.first(),
        peerAmountsMinor = base.drop(1),
    )
}

/** Equal split with deterministic remainder percentages (self/first participant gets it). */
fun equalSplitPercentages(participantCount: Int): List<Int> {
    require(participantCount > 0)
    val base = 100 / participantCount
    val remainder = 100 % participantCount
    return List(participantCount) { index -> base + if (index < remainder) 1 else 0 }
}
