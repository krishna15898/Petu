package com.mrperfectlyfine.petu.feature.period.ui.period

import org.junit.Assert.assertEquals
import org.junit.Test

class PeriodEstimateLabelTest {
    @Test
    fun `past present and future estimates describe the actual day offset`() {
        assertEquals("Period expected 8 days ago", periodEstimateLabel(-8))
        assertEquals("Period expected 1 day ago", periodEstimateLabel(-1))
        assertEquals("Period expected today", periodEstimateLabel(0))
        assertEquals("Period expected in 1 day", periodEstimateLabel(1))
        assertEquals("Period expected in 8 days", periodEstimateLabel(8))
    }
}
