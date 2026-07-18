package com.example.petu.feature.finance.ui.home

import org.junit.Assert.assertEquals
import org.junit.Test

class CurrencyFormatTest {

    @Test
    fun `formats minor units into whole-rupee amounts with Indian digit grouping`() {
        assertEquals("₹8,280", formatMinorAsRupees(828_000))
    }

    @Test
    fun `truncates paise rather than rounding`() {
        // 99 paise short of the next rupee - must still show ₹1, not ₹2.
        assertEquals("₹1", formatMinorAsRupees(199))
    }

    @Test
    fun `zero formats as zero rupees`() {
        assertEquals("₹0", formatMinorAsRupees(0))
    }

    @Test
    fun `negative amounts keep the sign`() {
        assertEquals("₹-500", formatMinorAsRupees(-50_000))
    }

    // Not asserting the exact grouping pattern past 1 lakh (e.g. "12,34,567" vs.
    // "1,234,567"): that depends on which ICU/CLDR locale data the runtime bundles,
    // which differs between a desktop JDK (this test) and Android's own ICU
    // implementation (the real runtime) - not something this JVM unit test can
    // verify either way. On-device verification owed, same as other formatting-
    // adjacent behavior flagged in PROGRESS.md.
}
