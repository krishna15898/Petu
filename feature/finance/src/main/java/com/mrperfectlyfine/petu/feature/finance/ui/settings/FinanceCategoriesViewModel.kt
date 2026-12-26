package com.mrperfectlyfine.petu.feature.finance.ui.settings

import androidx.lifecycle.viewModelScope
import com.mrperfectlyfine.petu.core.backup.BackupStateException
import com.mrperfectlyfine.petu.core.backup.BackupStateGate
import com.mrperfectlyfine.petu.core.ui.mvi.PetuViewModel
import com.mrperfectlyfine.petu.feature.finance.data.db.TxnDao
import com.mrperfectlyfine.petu.feature.finance.domain.categories.SpendCategorySettings
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

data class FinanceCategoriesState(
    val labels: List<String>? = null,
    val saving: Boolean = false,
    val error: String? = null,
)

@HiltViewModel
class FinanceCategoriesViewModel @Inject constructor(
    private val settings: SpendCategorySettings,
    private val gate: BackupStateGate,
    private val txns: TxnDao,
) : PetuViewModel<FinanceCategoriesState, Unit>(FinanceCategoriesState()) {
    init {
        viewModelScope.launch {
            combine(settings.preferences, txns.observeCustomCategories()) { choices, used ->
                choices.visibleLabels(used)
            }.collect { setState { copy(labels = it) } }
        }
    }

    fun setVisible(label: String, visible: Boolean) = save { settings.setVisible(label, visible) }

    fun rename(original: String, replacement: String) = save {
        settings.rename(original, replacement, txns.observeCustomCategories().first())
    }

    private fun save(change: suspend () -> Unit) {
        if (state.value.saving) return
        val generation = try {
            gate.captureCommandGeneration()
        } catch (error: BackupStateException) {
            setState { copy(error = error.message) }
            return
        }
        setState { copy(saving = true, error = null) }
        viewModelScope.launch {
            try {
                gate.withCommandGeneration(generation) { change() }
                sendEffect(Unit)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: BackupStateException) {
                setState { copy(error = error.message) }
            } catch (_: Exception) {
                setState { copy(error = "Couldn't save this change. Try again.") }
            } finally {
                setState { copy(saving = false) }
            }
        }
    }

    fun clearError() = setState { copy(error = null) }
}
