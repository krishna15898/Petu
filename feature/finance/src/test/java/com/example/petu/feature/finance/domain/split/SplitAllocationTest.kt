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
    @Test
    fun `339 rupees 20 paise splits into exactly 169 rupees 60 paise each`() {
        assertEquals(listOf(16_960L, 16_960L), equalSplitAmounts(33_920L, 2))
    }

    @Test
    fun `odd paise equal split preserves the original total without duplication`() {
        val shares = equalSplitAmounts(8_481L, 2)
        assertEquals(8_481L, shares.sum())
        assertEquals(listOf(4_241L, 4_240L), shares)
    }
}

