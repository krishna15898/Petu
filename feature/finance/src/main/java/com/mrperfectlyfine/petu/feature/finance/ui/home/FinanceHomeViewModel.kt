package com.mrperfectlyfine.petu.feature.finance.ui.home

import androidx.lifecycle.viewModelScope
import com.mrperfectlyfine.petu.core.backup.BackupStateException
import com.mrperfectlyfine.petu.core.backup.BackupStateGate
import com.mrperfectlyfine.petu.core.common.LocalDateSource
import com.mrperfectlyfine.petu.core.common.LocalDay
import com.mrperfectlyfine.petu.core.ui.feedback.ActionFeedback
import com.mrperfectlyfine.petu.core.ui.mvi.PetuViewModel
import com.mrperfectlyfine.petu.feature.finance.data.db.CategoryTotal
import com.mrperfectlyfine.petu.feature.finance.data.model.PendingSplit
import com.mrperfectlyfine.petu.core.sharing.data.model.SavedPerson
import com.mrperfectlyfine.petu.feature.finance.data.model.Txn
import com.mrperfectlyfine.petu.feature.finance.domain.repository.FinanceRepository
import com.mrperfectlyfine.petu.core.sharing.domain.NearbySharingNetwork
import com.mrperfectlyfine.petu.feature.finance.domain.split.SharingRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import java.time.DayOfWeek
import java.time.Instant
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
    val pendingExpenses: List<PendingSharedExpense> = emptyList(),
    val splitTxnIds: Map<String, Long> = emptyMap(),
)

private data class PeriodCategoryTotals(val selection: PeriodSelection, val day: LocalDay, val totals: List<CategoryTotal>)

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class FinanceHomeViewModel @Inject constructor(
    private val repository: FinanceRepository,
    private val feedback: ActionFeedback,
    private val sharing: SharingRepository,
    private val splitNetwork: NearbySharingNetwork,
    private val localDateSource: LocalDateSource,
    private val backupGate: BackupStateGate,
) : PetuViewModel<FinanceHomeUiState, Nothing>(FinanceHomeUiState()) {

    private val periodSelectionFlow = MutableStateFlow(PeriodSelection())

    init {
        val periodTotalsFlow = combine(periodSelectionFlow, localDateSource.current) { selection, day -> selection to day }
            .flatMapLatest { (selection, day) ->
                val (start, end) = rangeFor(selection, day)
                repository.getCategoryTotalsForRange(start, end).map { totals -> PeriodCategoryTotals(selection, day, totals) }
            }

        viewModelScope.launch {
            combine(
                repository.getAllTxns(),
                periodTotalsFlow,
                sharing.people,
                sharing.outbox,
            ) { allTxns, periodTotals, people, outbox ->
                val (start, end) = rangeFor(periodTotals.selection, periodTotals.day)
                FinanceHomeUiState(
                    selectedMonth = YearMonth.from(start.atZone(periodTotals.day.zone)),
                    periodSelection = periodTotals.selection,
                    periodLabel = labelFor(periodTotals.selection, periodTotals.day),
                    periodSpendMinor = periodTotals.totals.sumOf { it.total },
                    categoryTotals = periodTotals.totals,
                    recentTxns = allTxns
                        .filter { !it.occurredAt.isBefore(start) && !it.occurredAt.isAfter(end) }
                        .take(5),
                    people = people,
                    outbox = outbox,
                    pendingExpenses = pendingSharedExpenses(allTxns, outbox),
                    splitTxnIds = allTxns.mapNotNull { txn -> txn.splitGroupId?.let { it to txn.id } }.toMap(),
                )
            }.collect { newState -> setState { newState } }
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

    fun onDeleteTransaction(id: Long) {
        val generation = try {
            backupGate.captureCommandGeneration()
        } catch (error: BackupStateException) {
            feedback.show(error.message.orEmpty())
            return
        }
        viewModelScope.launch {
            try {
                backupGate.withStableState(generation) { repository.deleteTxn(id) }
                feedback.show("Transaction deleted")
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: BackupStateException) {
                feedback.show(error.message.orEmpty())
            } catch (_: Exception) {
                feedback.show("Couldn't delete this transaction. Try again.")
            }
        }
    }

    fun retrySharedExpenses() {
        splitNetwork.syncNow("split")
        feedback.show("Checking shared expenses")
    }

    /** End is the last millisecond of the period, so browsing a period stays stable while the screen is open. */
    private fun rangeFor(selection: PeriodSelection, day: LocalDay): Pair<Instant, Instant> = when (selection.period) {
        SpendPeriod.MONTH -> {
            val start = day.date.withDayOfMonth(1).plusMonths(selection.offset.toLong())
            start.atStartOfDay(day.zone).toInstant() to start.plusMonths(1).atStartOfDay(day.zone).toInstant().minusMillis(1)
        }
        SpendPeriod.WEEK -> {
            val start = day.date.with(DayOfWeek.MONDAY).plusWeeks(selection.offset.toLong())
            start.atStartOfDay(day.zone).toInstant() to start.plusWeeks(1).atStartOfDay(day.zone).toInstant().minusMillis(1)
        }
    }

    private fun labelFor(selection: PeriodSelection, day: LocalDay): String = when (selection.period) {
        SpendPeriod.MONTH -> if (selection.isCurrent) {
            "This month"
        } else {
            MONTH_LABEL_FORMAT.format(day.date.withDayOfMonth(1).plusMonths(selection.offset.toLong()))
        }
        SpendPeriod.WEEK -> if (selection.isCurrent) {
            "This week"
        } else {
            val start = day.date.with(DayOfWeek.MONDAY).plusWeeks(selection.offset.toLong())
            "${WEEK_LABEL_FORMAT.format(start)} - ${WEEK_LABEL_FORMAT.format(start.plusDays(6))}"
        }
    }

    private companion object {
        val MONTH_LABEL_FORMAT: DateTimeFormatter = DateTimeFormatter.ofPattern("MMMM yyyy")
        val WEEK_LABEL_FORMAT: DateTimeFormatter = DateTimeFormatter.ofPattern("MMM d")
    }
}
