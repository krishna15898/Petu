package com.mrperfectlyfine.petu.feature.period.ui.home

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import com.mrperfectlyfine.petu.core.backup.BackupStateException
import com.mrperfectlyfine.petu.core.backup.BackupStateGate
import com.mrperfectlyfine.petu.core.common.LocalDateSource
import com.mrperfectlyfine.petu.feature.period.ui.PeriodCommandToken
import com.mrperfectlyfine.petu.core.ui.feedback.ActionFeedback
import com.mrperfectlyfine.petu.core.ui.mvi.PetuViewModel
import com.mrperfectlyfine.petu.feature.period.data.model.CycleEntry
import com.mrperfectlyfine.petu.feature.period.data.model.SymptomLog
import com.mrperfectlyfine.petu.feature.period.domain.model.CycleProjection
import com.mrperfectlyfine.petu.feature.period.domain.model.CycleCalculator
import com.mrperfectlyfine.petu.feature.period.domain.sharing.PeriodPartnerRepository
import com.mrperfectlyfine.petu.feature.period.ui.symptom.displayLabel
import kotlinx.coroutines.flow.flowOf
import com.mrperfectlyfine.petu.feature.period.domain.model.CycleStats
import com.mrperfectlyfine.petu.feature.period.domain.model.OvulationWindow
import com.mrperfectlyfine.petu.feature.period.domain.repository.PeriodRepository
import com.mrperfectlyfine.petu.feature.period.domain.repository.DuplicateCycleStartException
import com.mrperfectlyfine.petu.feature.period.ui.history.CycleEditorEffect
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.CancellationException
import java.time.LocalDate
import java.time.YearMonth
import javax.inject.Inject

data class PeriodHomeUiState(
    val isLoaded: Boolean = false,
    val today: LocalDate = LocalDate.now(),
    val month: YearMonth = YearMonth.now(),
    val periodDatesInMonth: Set<LocalDate> = emptySet(),
    val predictedPeriodDatesInMonth: Set<LocalDate> = emptySet(),
    val ovulationDatesInMonth: Set<LocalDate> = emptySet(),
    val fertileWindowDatesInMonth: Set<LocalDate> = emptySet(),
    val symptomDatesInMonth: Set<LocalDate> = emptySet(),
    val loggedSymptomDates: Set<LocalDate> = emptySet(),
    val stats: CycleStats = CycleStats(),
    val openCycle: CycleEntry? = null,
    /** Retain complete entries so tapping a day can edit its existing period. */
    val entries: List<CycleEntry> = emptyList(),
    val showPartner: Boolean = false,
    val partnerCalendarAvailable: Boolean = false,
    val partnerLinkId: String? = null,
    val partnerName: String? = null,
    val partnerSharing: Boolean = false,
    val partnerEntries: List<CycleEntry> = emptyList(),
    val partnerSymptoms: Map<LocalDate, String> = emptyMap(),
    val isSavingCycle: Boolean = false,
    val cycleSaveError: String? = null,
)

/** Everything a month recompute needs, besides the target month itself - cached so
 * onPreviousMonth/onNextMonth can re-slice into a different month without a fresh
 * round-trip through every flow just to change which window of it is visible. */
private data class LoadedData(
    val today: LocalDate,
    val entries: List<CycleEntry> = emptyList(),
    val stats: CycleStats = CycleStats(),
    val projections: List<CycleProjection> = emptyList(),
    val retrospective: List<OvulationWindow> = emptyList(),
    val symptomLogs: List<SymptomLog> = emptyList(),
    val partner: PartnerCalendarData? = null,
)

@HiltViewModel
@OptIn(ExperimentalCoroutinesApi::class)
class PeriodHomeViewModel @Inject constructor(
    private val repository: PeriodRepository,
    private val feedback: ActionFeedback,
    private val savedStateHandle: SavedStateHandle,
    private val localDateSource: LocalDateSource,
    private val stability: BackupStateGate? = null,
    partners: PeriodPartnerRepository? = null,
) : PetuViewModel<PeriodHomeUiState, CycleEditorEffect>(initialState(savedStateHandle, localDateSource.current.value.date)) {

    private var loaded = LoadedData(state.value.today)

    init {
        val shared = partners?.let { combine(it.links, it.records, ::partnerCalendarData) } ?: flowOf(null)
        viewModelScope.launch {
            localDateSource.current.flatMapLatest { day ->
                combine(
                    repository.getAllCycleEntries(),
                    repository.getCycleStats(day.date),
                    repository.getCycleProjections(today = day.date),
                    repository.getRetrospectiveOvulations(day.date),
                    repository.getAllSymptomLogs(),
                ) { entries, stats, projections, retrospective, symptomLogs ->
                    LoadedData(day.date, entries, stats, projections, retrospective, symptomLogs)
                }
            }.combine(shared) { own, partner -> own.copy(partner = partner) }.collect { data ->
                loaded = data
                if (data.partner?.hasSharedHistory != true) savedStateHandle[PARTNER_VIEW_KEY] = false
                setState { recomputeForMonth(month, data) }
            }
        }
    }

    fun showPartnerCalendar(show: Boolean) {
        if (show && loaded.partner?.hasSharedHistory != true) return
        savedStateHandle[PARTNER_VIEW_KEY] = show
        setState { copy(showPartner = show).recomputeForMonth(month, loaded) }
    }

    fun onPreviousMonth() = moveMonth(-1)
    fun onNextMonth() = moveMonth(1)

    private fun moveMonth(offset: Long) {
        val next = state.value.month.plusMonths(offset)
        savedStateHandle[BROWSED_MONTH_KEY] = next.toString()
        setState { if (isLoaded) recomputeForMonth(next, loaded) else copy(month = next) }
    }

    /** Registers a new period, or saves edits to an existing one selected from the calendar. */
    fun onLogPeriod(id: Long?, startDate: LocalDate, endDate: LocalDate?) {
        if (state.value.isSavingCycle || state.value.showPartner) return
        val command = try { PeriodCommandToken.capture(stability) }
            catch (e: BackupStateException) { setState { copy(cycleSaveError = e.message) }; return }
        setState { copy(isSavingCycle = true, cycleSaveError = null) }
        viewModelScope.launch {
            try {
                command.run { repository.upsertCycleEntry(CycleEntry(id = id ?: 0, startDate = startDate, endDate = endDate)) }
                setState { copy(isSavingCycle = false) }
                feedback.show(if (id == null) "Period logged" else "Period updated")
                sendEffect(CycleEditorEffect.Saved)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: DuplicateCycleStartException) {
                setState { copy(isSavingCycle = false, cycleSaveError = "A period is already logged for this start date. Choose another date.") }
            } catch (e: BackupStateException) {
                setState { copy(isSavingCycle = false, cycleSaveError = e.message) }
            } catch (_: Exception) {
                setState { copy(isSavingCycle = false, cycleSaveError = "Couldn't save period. Please try again.") }
            }
        }
    }

    fun onCycleEditorOpened() = setState { copy(cycleSaveError = null) }

    private fun PeriodHomeUiState.recomputeForMonth(newMonth: YearMonth, data: LoadedData): PeriodHomeUiState {
        val partner = data.partner
        val partnerView = showPartner && partner?.hasSharedHistory == true
        val partnerEntries = partner?.cycles.orEmpty()
        val visible = if (partnerView) LoadedData(
            today = data.today, entries = partnerEntries,
            stats = CycleCalculator.computeStats(partnerEntries, data.today),
            projections = CycleCalculator.projectFutureCycles(partnerEntries, today = data.today),
            retrospective = CycleCalculator.retrospectiveOvulations(partnerEntries, data.today),
        ) else data
        val today = data.today
        val monthStart = newMonth.atDay(1)
        val monthEnd = newMonth.atEndOfMonth()
        val symptomDates = if (partnerView) partner!!.symptoms.map { it.date }.toSet() else data.symptomLogs.map { it.date }.toSet()

        return copy(
            isLoaded = true,
            showPartner = partnerView,
            partnerCalendarAvailable = partner?.hasSharedHistory == true,
            partnerLinkId = partner?.linkId,
            partnerName = partner?.name,
            partnerSharing = partner?.sharing == true,
            partnerEntries = partnerEntries,
            partnerSymptoms = partner?.symptoms.orEmpty().associate { entry -> entry.date to
                (listOf(entry.tags.joinToString { it.displayLabel() }) + listOfNotNull(entry.note) + entry.additionalNotes)
                    .filter(String::isNotBlank).joinToString("\n") },
            today = today,
            month = newMonth,
            periodDatesInMonth = periodDatesForMonth(visible.entries, monthStart, monthEnd, today),
            predictedPeriodDatesInMonth = predictedPeriodDatesForMonth(visible.projections, monthStart, monthEnd),
            ovulationDatesInMonth = ovulationDatesForMonth(visible.projections, visible.retrospective, monthStart, monthEnd),
            fertileWindowDatesInMonth = fertileWindowDatesForMonth(visible.projections, visible.retrospective, monthStart, monthEnd),
            loggedSymptomDates = symptomDates,
            symptomDatesInMonth = symptomDates
                .filter { !it.isBefore(monthStart) && !it.isAfter(monthEnd) }
                .toSet(),
            stats = visible.stats,
            openCycle = data.entries.filter { it.endDate == null }.maxByOrNull { it.startDate },
            entries = data.entries,
        )
    }

    /** Every logged day within [monthStart, monthEnd] - from each entry's startDate through (endDate ?: today). */
    private fun periodDatesForMonth(
        entries: List<CycleEntry>,
        monthStart: LocalDate,
        monthEnd: LocalDate,
        today: LocalDate,
    ): Set<LocalDate> = entries
        .flatMap { entry ->
            val end = entry.endDate ?: today
            datesInRangeForMonth(entry.startDate, end, monthStart, monthEnd)
        }
        .toSet()

    private fun predictedPeriodDatesForMonth(
        projections: List<CycleProjection>,
        monthStart: LocalDate,
        monthEnd: LocalDate,
    ): Set<LocalDate> = projections
        .flatMap { projection ->
            datesInRangeForMonth(projection.periodStart, projection.periodEnd, monthStart, monthEnd)
        }
        .toSet()

    private fun ovulationDatesForMonth(
        projections: List<CycleProjection>,
        retrospective: List<OvulationWindow>,
        monthStart: LocalDate,
        monthEnd: LocalDate,
    ): Set<LocalDate> = (projections.map { it.ovulationWindow.ovulationDate } + retrospective.map { it.ovulationDate })
        .filter { !it.isBefore(monthStart) && !it.isAfter(monthEnd) }
        .toSet()

    private fun fertileWindowDatesForMonth(
        projections: List<CycleProjection>,
        retrospective: List<OvulationWindow>,
        monthStart: LocalDate,
        monthEnd: LocalDate,
    ): Set<LocalDate> = (projections.map { it.ovulationWindow } + retrospective)
        .flatMap { window ->
            datesInRangeForMonth(window.fertileWindowStart, window.fertileWindowEnd, monthStart, monthEnd)
        }
        .toSet()

    private companion object {
        const val BROWSED_MONTH_KEY = "period.browsedMonth"
        const val PARTNER_VIEW_KEY = "period.partnerCalendar"

        fun initialState(handle: SavedStateHandle, today: LocalDate) = PeriodHomeUiState(
            today = today,
            showPartner = handle[PARTNER_VIEW_KEY] ?: false,
            month = handle.get<String>(BROWSED_MONTH_KEY)?.let(YearMonth::parse) ?: YearMonth.from(today),
        )
    }
}
