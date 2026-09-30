package com.example.petu.feature.finance.data.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CategoryTest {
    @Test
    fun `custom category labels are normalized for storage`() {
        assertEquals("Gifts for family", normalizeCustomCategoryLabel("  gifts   for family  "))
    }

    @Test
    fun `built in labels match case insensitively`() {
        assertEquals(Category.FOOD_DELIVERY, builtInCategoryForLabel("food delivery"))
        assertNull(builtInCategoryForLabel("Gifts"))
    }

    @Test
    fun `transaction display label prefers custom category`() {
        val txn = Txn(
            amountMinor = 100,
            direction = Direction.DEBIT,
            merchant = "Gift shop",
            category = Category.OTHER,
            customCategory = "Gifts",
            occurredAt = java.time.Instant.EPOCH,
        )
        assertEquals("Gifts", txn.categoryLabel)
    }
}
