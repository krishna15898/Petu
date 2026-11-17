package com.mrperfectlyfine.petu.ui.dashboard

import androidx.lifecycle.viewModelScope
import com.mrperfectlyfine.petu.core.backup.AutoBackupScheduler
import com.mrperfectlyfine.petu.core.backup.BackupStateException
import com.mrperfectlyfine.petu.core.backup.BackupStateGate
import com.mrperfectlyfine.petu.core.common.LocalDateSource
import com.mrperfectlyfine.petu.core.ui.feedback.ActionFeedback
import com.mrperfectlyfine.petu.core.ui.mvi.PetuViewModel
import com.mrperfectlyfine.petu.data.preferences.HomeLayout
import com.mrperfectlyfine.petu.data.preferences.HomeLayoutSettings
import dagger.hilt.android.lifecycle.HiltViewModel
import java.time.LocalDate
import javax.inject.Inject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch

data class DashboardUiState(
    val today: LocalDate,
    val layout: HomeLayout = HomeLayout(),
)

sealed interface DashboardEffect

@HiltViewModel
class DashboardViewModel @Inject constructor(
    dates: LocalDateSource,
    private val settings: HomeLayoutSettings,
    private val gate: BackupStateGate,
    private val backups: AutoBackupScheduler,
    private val feedback: ActionFeedback,
) : PetuViewModel<DashboardUiState, DashboardEffect>(DashboardUiState(today = dates.current.value.date)) {
    init {
        viewModelScope.launch {
            combine(dates.current, settings.layout) { day, layout -> DashboardUiState(day.date, layout) }
                .collect { state -> setState { state } }
        }
    }

    fun customize(change: (HomeLayout) -> HomeLayout) {
        val generation = try { gate.captureCommandGeneration() }
        catch (blocked: BackupStateException) { feedback.show(blocked.message.orEmpty()); return }
        viewModelScope.launch {
            try {
                gate.withStableState(generation) {
                    settings.update(change)
                    backups.requestBackup()
                }
            } catch (cancelled: CancellationException) { throw cancelled }
            catch (blocked: BackupStateException) { feedback.show(blocked.message.orEmpty()) }
            catch (_: Exception) { feedback.show("Couldn’t save the Home layout. Try again.") }
        }
    }
}
