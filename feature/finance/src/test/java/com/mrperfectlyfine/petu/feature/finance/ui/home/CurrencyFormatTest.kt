package com.mrperfectlyfine.petu.feature.finance.ui.home

import org.junit.Assert.assertEquals
import org.junit.Test

class CurrencyFormatTest {
    @Test fun `split shares retain every paise in the UI`() {
        assertEquals("₹339.20", formatMinorAsRupees(33_920))
        assertEquals("₹169.60", formatMinorAsRupees(16_960))
        assertEquals("₹0.01", formatMinorAsRupees(1))
        assertEquals("₹0", formatMinorAsRupees(0))
    }
    @Test fun `whole rupees remain uncluttered and grouped`() {
        assertEquals("₹8,280", formatMinorAsRupees(828_000))
    }
}
