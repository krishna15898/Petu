package com.mrperfectlyfine.petu.feature.finance.data.db

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CategoryRuleSeedTest {

    @Test
    fun `seed has no duplicate merchant keys`() {
        val merchants = categoryRuleSeed.map { it.first }
        assertEquals(merchants.distinct().size, merchants.size)
    }

    @Test
    fun `seed is non-empty`() {
        assertTrue(categoryRuleSeed.isNotEmpty())
    }

    @Test
    fun `seed merchant keys are already normalized (uppercase, trimmed)`() {
        categoryRuleSeed.forEach { (merchant, _, _) ->
            assertEquals(merchant, merchant.trim().uppercase())
        }
    }
}
