package com.mrperfectlyfine.petu.feature.finance.data.model

import com.mrperfectlyfine.petu.feature.finance.domain.categories.SpendCategoryChoices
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

    private fun txn(id: Long, category: Category, date: Long, usedAt: Long? = null, custom: String? = null) =
        Txn(
            id = id,
            amountMinor = 100,
            direction = Direction.DEBIT,
            merchant = "Purchase",
            category = category,
            customCategory = custom,
            categoryUsedAtEpochMs = usedAt,
            occurredAt = java.time.Instant.ofEpochMilli(date),
        )

    @Test
    fun `recent categories follow use time even for backdated transactions`() {
        val txns = listOf(
            txn(1, Category.GROCERIES, 500),
            txn(2, Category.OTHER, 100, usedAt = 900, custom = "Gifts"),
            txn(3, Category.SHOPPING, 400),
            txn(4, Category.OTHER, 200, usedAt = 800, custom = "gifts"),
            txn(5, Category.RESTAURANTS, 300),
            txn(6, Category.FUEL, 250),
        )
        assertEquals(listOf("Gifts", "Groceries", "Shopping", "Restaurants"), recentCategoryLabels(txns))
    }

    @Test
    fun `removed categories stay out of recents and history until added again`() {
        val used = listOf("Gifts", "gifts", "Garden tools")
        val choices = SpendCategoryChoices().withCategory(" gifts ", false)
            .withCategory("RENT", false).withCategory(" New   hobby ", true)
        val labels = choices.visibleLabels(used)
        assertEquals(listOf("Garden tools", "New hobby"), labels.filter { builtInCategoryForLabel(it) == null })
        assertEquals(false, "Rent" in labels)
        val history = listOf(txn(3, Category.RENT, 9), txn(2, Category.OTHER, 7, custom = "Gifts"), txn(1, Category.FUEL, 1))
        assertEquals(listOf("Fuel"), recentCategoryLabels(history, labels))
        assertEquals(listOf("Garden tools", "Gifts", "New hobby"), choices.withCategory("gifts", true)
            .visibleLabels(used).filter { builtInCategoryForLabel(it) == null })
        assertEquals(1, choices.withCategory("rent", true).visibleLabels(used).count { it == "Rent" })
    }

    @Test
    fun `editing a transaction date does not reorder legacy capture categories`() {
        val captured = txn(1, Category.GROCERIES, 9999).copy(originalOccurredAtEpochMs = 100)
        val recent = txn(2, Category.SHOPPING, 200)
        assertEquals(listOf("Shopping", "Groceries"), recentCategoryLabels(listOf(captured, recent)))
    }

    @Test
    fun `substring search preserves recent order then alphabetical remainder`() {
        val all = listOf("Gifts for family", "Family travel", "Family meals", "Family outings", "Other")
        val recent = listOf("Family outings", "Gifts for family")
        assertEquals(
            listOf("Family outings", "Gifts for family", "Family meals", "Family travel"),
            orderedCategoryLabels(all, recent, "AMIL"),
        )
        assertEquals(
            listOf("Family outings", "Gifts for family", "Family meals", "Family travel", "Other"),
            orderedCategoryLabels(all, recent, ""),
        )
    }
}
