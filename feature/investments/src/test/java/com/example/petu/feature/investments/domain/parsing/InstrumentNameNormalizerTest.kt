package com.example.petu.feature.investments.domain.parsing

import org.junit.Assert.assertEquals
import org.junit.Test

class InstrumentNameNormalizerTest {

    @Test
    fun `strips direct-growth plan wording down to the scheme's distinguishing name`() {
        assertEquals("HDFC FLEXICAP", InstrumentNameNormalizer.normalize("HDFC Flexicap Fund - Direct Plan - Growth"))
    }

    @Test
    fun `strips punctuation-joined plan wording the same way`() {
        assertEquals("HDFC FLEXICAP", InstrumentNameNormalizer.normalize("HDFC Flexicap Fund(Direct-Growth)"))
    }

    @Test
    fun `a bare ticker is left unchanged`() {
        assertEquals("TCS", InstrumentNameNormalizer.normalize("TCS"))
    }

    @Test
    fun `collapses repeated whitespace`() {
        assertEquals("AXIS BLUECHIP", InstrumentNameNormalizer.normalize("  Axis   Bluechip   Fund  "))
    }
}
