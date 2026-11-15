package com.mrperfectlyfine.petu.feature.finance.domain.parsing

import org.junit.Assert.assertEquals
import org.junit.Test

class MerchantNormalizerTest {

    @Test
    fun `passes through an already-clean merchant name`() {
        assertEquals("SWIGGY", MerchantNormalizer.normalize("SWIGGY"))
    }

    @Test
    fun `uppercases and collapses punctuation to spaces`() {
        assertEquals("UBER TRIP", MerchantNormalizer.normalize("Uber *Trip"))
    }

    @Test
    fun `collapses repeated whitespace`() {
        assertEquals("BIG BAZAAR", MerchantNormalizer.normalize("Big   Bazaar"))
    }

    @Test
    fun `strips trailing corporate-entity suffixes down to the core brand name`() {
        assertEquals("UBER", MerchantNormalizer.normalize("Uber India Systems Private Limited"))
    }

    @Test
    fun `does not strip a dot-com domain suffix - not a recognized noise token`() {
        assertEquals("NETFLIX COM", MerchantNormalizer.normalize("Netflix.com"))
    }
}
