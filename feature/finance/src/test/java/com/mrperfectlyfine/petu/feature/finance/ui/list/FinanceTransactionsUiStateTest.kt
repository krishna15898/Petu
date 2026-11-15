package com.mrperfectlyfine.petu.feature.finance.ui.list

import com.mrperfectlyfine.petu.feature.finance.data.model.Category
import com.mrperfectlyfine.petu.feature.finance.data.model.Direction
import com.mrperfectlyfine.petu.feature.finance.data.model.Txn
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.Instant
import java.time.YearMonth

class FinanceTransactionsUiStateTest {
    private val txns = listOf(
        txn(6, 7, Category.OTHER, "Morning coffee").copy(customCategory = "Coffee"),
        txn(5, 8, Category.FOOD_DELIVERY, "Dinner payment").copy(merchantNormalized = "zomato"),
        txn(4, null, Category.GROCERIES, "Cash groceries"),
        txn(3, 7, Category.SHOPPING, "New shoes"),
        txn(2, 8, Category.GROCERIES, "Weekly groceries"),
        txn(1, 7, Category.GROCERIES, "Vegetables"),
    )
    private val state = FinanceTransactionsUiState(selectedMonth = YearMonth.of(2026, 10), allTxns = txns)

    @Test fun `all filters retain the original transaction order including unassigned spends`() {
        assertEquals(listOf(6L, 5L, 4L, 3L, 2L, 1L), state.visibleIds())
    }

    @Test fun `category alone includes matching transactions across accounts`() {
        assertEquals(listOf(4L, 2L, 1L), state.copy(categoryFilter = "Groceries").visibleIds())
        assertEquals(listOf(6L), state.copy(categoryFilter = "coffee").visibleIds())
    }

    @Test fun `account alone includes all categories assigned to that account id`() {
        assertEquals(
            listOf(6L, 3L, 1L),
            state.copy(accountFilter = TransactionAccountFilter.Assigned(7)).visibleIds(),
        )
    }

    @Test fun `category and account narrow the list together`() {
        val filtered = state.copy(categoryFilter = "Groceries", accountFilter = TransactionAccountFilter.Assigned(7))
        assertEquals(listOf(1L), filtered.visibleIds())
        assertEquals(listOf(2L), filtered.copy(accountFilter = TransactionAccountFilter.Assigned(8)).visibleIds())
        assertEquals(emptyList<Long>(), filtered.copy(categoryFilter = "Food delivery").visibleIds())
    }

    @Test fun `clearing either filter keeps the other selection applied`() {
        val filtered = state.copy(categoryFilter = "Groceries", accountFilter = TransactionAccountFilter.Assigned(8))
        assertEquals(listOf(5L, 2L), filtered.copy(categoryFilter = null).visibleIds())
        assertEquals(listOf(4L, 2L, 1L), filtered.copy(accountFilter = TransactionAccountFilter.All).visibleIds())
    }

    @Test fun `no account includes only unassigned transactions and combines with category`() {
        val unassigned = state.copy(accountFilter = TransactionAccountFilter.Unassigned)
        assertEquals(listOf(4L), unassigned.visibleIds())
        assertEquals(listOf(4L), unassigned.copy(categoryFilter = "Groceries").visibleIds())
        assertEquals(emptyList<Long>(), unassigned.copy(categoryFilter = "Shopping").visibleIds())
    }

    @Test fun `search narrows category and account results by title or normalized merchant`() {
        val filtered = state.copy(categoryFilter = "Food delivery", accountFilter = TransactionAccountFilter.Assigned(8))
        assertEquals(listOf(5L), filtered.copy(searchQuery = "DINNER").visibleIds())
        assertEquals(listOf(5L), filtered.copy(searchQuery = "ZOMATO").visibleIds())
        assertEquals(emptyList<Long>(), filtered.copy(searchQuery = "groceries").visibleIds())
        assertEquals(
            emptyList<Long>(),
            filtered.copy(searchQuery = "zomato", accountFilter = TransactionAccountFilter.Assigned(7)).visibleIds(),
        )
    }

    private fun FinanceTransactionsUiState.visibleIds(): List<Long> = visibleTxns.map { it.id }

    private fun txn(id: Long, accountId: Long?, category: Category, title: String) = Txn(
        id = id,
        accountId = accountId,
        amountMinor = 15_000,
        direction = Direction.DEBIT,
        merchant = title,
        category = category,
        occurredAt = Instant.parse("2026-10-06T10:00:00Z").plusSeconds(id),
    )
}
