package com.example.petu.feature.finance.ui.home

import androidx.lifecycle.viewModelScope
import com.example.petu.core.ui.feedback.ActionFeedback
import com.example.petu.core.ui.mvi.PetuViewModel
import com.example.petu.feature.finance.data.db.CategoryTotal
import com.example.petu.feature.finance.data.model.Account
import com.example.petu.feature.finance.data.model.PendingSplit
import com.example.petu.feature.finance.data.model.SavedPerson
import com.example.petu.feature.finance.data.model.Txn
import com.example.petu.feature.finance.domain.ai.background.FinanceAiJobState
import com.example.petu.feature.finance.domain.ai.background.FinanceAiJobStore
import com.example.petu.feature.finance.domain.repository.FinanceRepository
import com.example.petu.feature.finance.domain.split.FinanceSplitNetwork
import com.example.petu.feature.finance.domain.split.SharingRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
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
    val accounts: List<Account> = emptyList(),
    val periodSelection: PeriodSelection = PeriodSelection(),
    val periodLabel: String = "This month",
    val periodSpendMinor: Long = 0,
    val categoryTotals: List<CategoryTotal> = emptyList(),
    val recentTxns: List<Txn> = emptyList(),
    val aiJobStates: Map<Long, FinanceAiJobState> = emptyMap(),
    val people: List<SavedPerson> = emptyList(),
    val outbox: List<PendingSplit> = emptyList(),
)

private data class PeriodCategoryTotals(val selection: PeriodSelection, val totals: List<CategoryTotal>)

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class FinanceHomeViewModel @Inject constructor(
    private val repository: FinanceRepository,
    private val feedback: ActionFeedback,
    private val sharing: SharingRepository,
    private val splitNetwork: FinanceSplitNetwork,
    private val aiJobStore: FinanceAiJobStore,
) : PetuViewModel<FinanceHomeUiState, Nothing>(FinanceHomeUiState()) {

    private val zone = ZoneId.systemDefault()
    private val periodSelectionFlow = MutableStateFlow(PeriodSelection())

    init {
        val periodTotalsFlow = periodSelectionFlow.flatMapLatest { selection ->
            val (start, end) = rangeFor(selection)
            repository.getCategoryTotalsForRange(start, end).map { totals -> PeriodCategoryTotals(selection, totals) }
        }

        viewModelScope.launch {
            val transactionsWithAi = combine(repository.getAllTxns(), aiJobStore.jobs) { txns, jobs ->
                txns to jobs.associate { it.txnId to it.state }
            }
            combine(
                repository.getActiveAccounts(),
                transactionsWithAi,
                periodTotalsFlow,
                sharing.people,
                sharing.outbox,
            ) { accounts, txnAi, periodTotals, people, outbox ->
                FinanceHomeUiState(
                    accounts = accounts,
                    periodSelection = periodTotals.selection,
                    periodLabel = labelFor(periodTotals.selection),
                    periodSpendMinor = periodTotals.totals.sumOf { it.total },
                    categoryTotals = periodTotals.totals,
                    recentTxns = txnAi.first.take(5),
                    aiJobStates = txnAi.second,
                    people = people,
                    outbox = outbox,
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

    fun retrySharedExpenses() {
        splitNetwork.syncNow()
        feedback.show("Checking shared expenses")
    }

    /** Gives an auto-detected account/card a friendly user-facing name. */
    fun onAccountSaved(account: Account, name: String) {
        val cleaned = name.trim()
        if (cleaned.isBlank()) return
        viewModelScope.launch {
            // A fresh notification can update captured balance metadata while this
            // dialog is open; re-read the account so renaming never overwrites it.
            val latest = repository.getActiveAccounts().first().firstOrNull { it.id == account.id } ?: return@launch
            repository.upsertAccount(latest.copy(name = cleaned))
            feedback.show("Account name saved")
        }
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
