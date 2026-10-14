package com.example.petu.feature.finance.ui.home

import androidx.lifecycle.viewModelScope
import com.example.petu.core.ui.feedback.ActionFeedback
import com.example.petu.core.ui.mvi.PetuViewModel
import com.example.petu.feature.finance.data.db.CategoryTotal
import com.example.petu.feature.finance.data.model.PendingSplit
import com.example.petu.core.sharing.data.model.SavedPerson
import com.example.petu.feature.finance.data.model.Txn
import com.example.petu.feature.finance.domain.repository.FinanceRepository
import com.example.petu.core.sharing.domain.NearbySharingNetwork
import com.example.petu.feature.finance.domain.split.SharingRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import javax.inject.Inject

/**
 * WEEK remains supported by the range logic for the deferred weekly-aggregation
 * roadmap item. The current Spends UI intentionally exposes monthly aggregation only.
 */
enum class SpendPeriod { WEEK, MONTH }

/** [offset] periods back from the current one (0 = current); never positive - no browsing into the future. */
data class PeriodSelection(val period: SpendPeriod = SpendPeriod.MONTH, val offset: Int = 0) {
    val isCurrent: Boolean get() = offset == 0
}

data class FinanceHomeUiState(
    val selectedMonth: YearMonth = YearMonth.now(),
    val periodSelection: PeriodSelection = PeriodSelection(),
    val periodLabel: String = "This month",
    val periodSpendMinor: Long = 0,
    val categoryTotals: List<CategoryTotal> = emptyList(),
    val recentTxns: List<Txn> = emptyList(),
    val people: List<SavedPerson> = emptyList(),
    val outbox: List<PendingSplit> = emptyList(),
    val monthlyBudgetMinor: Long? = null,
    val budgetLoaded: Boolean = false,
    val budgetEditor: BudgetEditorState? = null,
)

data class BudgetEditorState(val amount: String, val saving: Boolean = false, val error: String? = null)

internal fun parseBudgetMinor(text: String): Long? = runCatching {
    val value = text.trim()
    require(value.length in 1..24 && Regex("[0-9]+(?:\\.[0-9]{0,2})?").matches(value))
    java.math.BigDecimal(value).movePointRight(2).longValueExact().takeIf { it > 0 }
}.getOrNull()

private data class PeriodCategoryTotals(val selection: PeriodSelection, val totals: List<CategoryTotal>)

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class FinanceHomeViewModel @Inject constructor(
    private val repository: FinanceRepository,
    private val feedback: ActionFeedback,
    private val sharing: SharingRepository,
    private val splitNetwork: NearbySharingNetwork,
    private val budgets: com.example.petu.feature.finance.domain.budget.FinanceBudgetSettings,
    private val backupGate: com.example.petu.core.backup.BackupStateGate,
) : PetuViewModel<FinanceHomeUiState, Nothing>(FinanceHomeUiState()) {

    private val zone = ZoneId.systemDefault()
    private val periodSelectionFlow = MutableStateFlow(PeriodSelection())

    init {
        val periodTotalsFlow = periodSelectionFlow.flatMapLatest { selection ->
            val (start, end) = rangeFor(selection)
            repository.getCategoryTotalsForRange(start, end).map { totals -> PeriodCategoryTotals(selection, totals) }
        }

        viewModelScope.launch {
            combine(
                repository.getAllTxns(),
                periodTotalsFlow,
                sharing.people,
                sharing.outbox,
                budgets.monthlyLimitMinor,
            ) { allTxns, periodTotals, people, outbox, budget ->
                val (start, end) = rangeFor(periodTotals.selection)
                FinanceHomeUiState(
                    selectedMonth = YearMonth.from(start.atZone(zone)),
                    periodSelection = periodTotals.selection,
                    periodLabel = labelFor(periodTotals.selection),
                    periodSpendMinor = periodTotals.totals.sumOf { it.total },
                    categoryTotals = periodTotals.totals,
                    recentTxns = allTxns
                        .filter { !it.occurredAt.isBefore(start) && !it.occurredAt.isAfter(end) }
                        .take(5),
                    people = people,
                    outbox = outbox,
                    monthlyBudgetMinor = budget,
                    budgetLoaded = true,
                )
            }.collect { newState -> setState { newState.copy(budgetEditor = budgetEditor) } }
        }
    }

    fun editBudget() {
        if (!state.value.budgetLoaded) return
        setState { copy(budgetEditor = BudgetEditorState(monthlyBudgetMinor?.let {
            java.math.BigDecimal.valueOf(it, 2).stripTrailingZeros().toPlainString()
        }.orEmpty())) }
    }

    fun changeBudgetAmount(amount: String) {
        setState { copy(budgetEditor = budgetEditor?.takeUnless { it.saving }?.copy(amount = amount) ?: budgetEditor) }
    }

    fun dismissBudget() { setState { if (budgetEditor?.saving == true) this else copy(budgetEditor = null) } }

    fun saveBudget(remove: Boolean = false) {
        val editor = state.value.budgetEditor?.takeUnless { it.saving } ?: return
        val limit = if (remove) null else parseBudgetMinor(editor.amount)
        if (!remove && limit == null) {
            setState { copy(budgetEditor = editor.copy(error = "Enter a positive amount with up to 2 decimal places.")) }
            return
        }
        val generation = try { backupGate.captureCommandGeneration() }
        catch (blocked: com.example.petu.core.backup.BackupStateException) {
            setState { copy(budgetEditor = editor.copy(error = blocked.message)) }; return
        }
        setState { copy(budgetEditor = editor.copy(saving = true, error = null)) }
        viewModelScope.launch {
            try {
                backupGate.withCommandGeneration(generation) { budgets.setMonthlyLimit(limit) }
                setState { copy(budgetEditor = null) }
            } catch (cancelled: kotlinx.coroutines.CancellationException) { throw cancelled }
            catch (error: Exception) {
                setState { copy(budgetEditor = editor.copy(error =
                    (error as? com.example.petu.core.backup.BackupStateException)?.message ?: "Couldn't save the budget. Please try again.")) }
            }
        }
    }

    fun onPeriodTypeSelected(period: SpendPeriod) {
        // Kept for the deferred Week/Month UI. Switching granularity resets to the
        // current period so an offset never silently changes its real-world meaning.
        periodSelectionFlow.value = PeriodSelection(period = period, offset = 0)
    }

    fun onPreviousPeriod() {
        val current = periodSelectionFlow.value
        periodSelectionFlow.value = current.copy(offset = current.offset - 1)
    }

    fun onNextPeriod() {
        val current = periodSelectionFlow.value
        if (!current.isCurrent) periodSelectionFlow.value = current.copy(offset = current.offset + 1)
    }

    fun retrySharedExpenses() {
        splitNetwork.syncNow("split")
        feedback.show("Checking shared expenses")
    }

    /** End is the last millisecond of the period, so browsing a period stays stable while the screen is open. */
    private fun rangeFor(selection: PeriodSelection): Pair<Instant, Instant> = when (selection.period) {
        SpendPeriod.MONTH -> {
            val start = LocalDate.now(zone).withDayOfMonth(1).plusMonths(selection.offset.toLong())
            start.atStartOfDay(zone).toInstant() to start.plusMonths(1).atStartOfDay(zone).toInstant().minusMillis(1)
        }
        SpendPeriod.WEEK -> {
            val start = LocalDate.now(zone).with(DayOfWeek.MONDAY).plusWeeks(selection.offset.toLong())
            start.atStartOfDay(zone).toInstant() to start.plusWeeks(1).atStartOfDay(zone).toInstant().minusMillis(1)
        }
    }

    private fun labelFor(selection: PeriodSelection): String = when (selection.period) {
        SpendPeriod.MONTH -> if (selection.isCurrent) {
            "This month"
        } else {
            MONTH_LABEL_FORMAT.format(LocalDate.now(zone).withDayOfMonth(1).plusMonths(selection.offset.toLong()))
        }
        SpendPeriod.WEEK -> if (selection.isCurrent) {
            "This week"
        } else {
            val start = LocalDate.now(zone).with(DayOfWeek.MONDAY).plusWeeks(selection.offset.toLong())
            "${WEEK_LABEL_FORMAT.format(start)} - ${WEEK_LABEL_FORMAT.format(start.plusDays(6))}"
        }
    }

    private companion object {
        val MONTH_LABEL_FORMAT: DateTimeFormatter = DateTimeFormatter.ofPattern("MMMM yyyy")
        val WEEK_LABEL_FORMAT: DateTimeFormatter = DateTimeFormatter.ofPattern("MMM d")
    }
}
