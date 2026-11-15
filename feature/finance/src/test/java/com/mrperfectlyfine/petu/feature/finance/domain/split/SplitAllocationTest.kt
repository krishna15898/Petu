package com.mrperfectlyfine.petu.feature.finance.domain.split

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

    @Test fun `zero weights stay zero and every paise goes to the remaining participants`() {
        assertEquals(listOf(25_677L, 0L), allocateWeightedAmounts(25_677, listOf(100, 0)))
        assertEquals(listOf(0L, 25_677L), allocateWeightedAmounts(25_677, listOf(0, 100)))
        assertEquals(listOf(1L, 0L, 1L), allocateWeightedAmounts(2, listOf(50, 0, 50)))
        assertEquals(0L, allocateSplitAmounts(100, 0, listOf(100)).selfAmountMinor)
        org.junit.Assert.assertTrue(runCatching { allocateWeightedAmounts(100, listOf(0, 0)) }.isFailure)
        org.junit.Assert.assertTrue(runCatching { allocateSplitAmounts(100, -1, listOf(101)) }.isFailure)
    }
}

