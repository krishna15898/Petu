package com.example.petu.feature.finance.domain.split

import org.junit.Assert.assertEquals
import org.junit.Test

class SplitAllocationTest {

    @Test
    fun `equal split percentages always total one hundred`() {
        assertEquals(listOf(50, 50), equalSplitPercentages(2))
        assertEquals(listOf(34, 33, 33), equalSplitPercentages(3))
        assertEquals(100, equalSplitPercentages(7).sum())
    }

    @Test
    fun `amount allocation preserves every paise`() {
        val result = allocateSplitAmounts(
            totalMinor = 25_677L,
            selfPercent = 34,
            peerPercents = listOf(33, 33),
        )

        assertEquals(25_677L, result.selfAmountMinor + result.peerAmountsMinor.sum())
        assertEquals(2, result.peerAmountsMinor.size)
    }

    @Test
    fun `percentage allocation is exact for common half split`() {
        val result = allocateSplitAmounts(
            totalMinor = 500_00L,
            selfPercent = 50,
            peerPercents = listOf(50),
        )

        assertEquals(250_00L, result.selfAmountMinor)
        assertEquals(listOf(250_00L), result.peerAmountsMinor)
    }
}
