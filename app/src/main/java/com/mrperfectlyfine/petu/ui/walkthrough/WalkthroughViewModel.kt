package com.mrperfectlyfine.petu.ui.walkthrough

import androidx.lifecycle.viewModelScope
import com.mrperfectlyfine.petu.core.ui.feedback.ActionFeedback
import com.mrperfectlyfine.petu.core.ui.mvi.PetuViewModel
import com.mrperfectlyfine.petu.data.preferences.WalkthroughSettings
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

data class WalkthroughState(
    val loaded: Boolean = false,
    val showIntroduction: Boolean = false,
    val saving: Boolean = false,
    val error: String? = null,
)

@HiltViewModel
class WalkthroughViewModel @Inject constructor(
    private val settings: WalkthroughSettings,
    private val feedback: ActionFeedback,
) : PetuViewModel<WalkthroughState, Nothing>(WalkthroughState()) {
    init {
        viewModelScope.launch {
            try {
                val completed = settings.isCompleted()
                setState { copy(loaded = true, showIntroduction = !completed) }
            }
            catch (cancelled: CancellationException) { throw cancelled }
            catch (_: Exception) {
                // An optional introduction must not block access to existing records.
                setState { copy(loaded = true) }
                feedback.show("Couldn't load the introduction. You can open App walkthrough in Settings.")
            }
        }
    }

    fun finish() {
        if (state.value.saving) return
        setState { copy(saving = true, error = null) }
        viewModelScope.launch {
            try {
                settings.complete()
                setState { copy(showIntroduction = false, saving = false) }
            } catch (cancelled: CancellationException) { throw cancelled }
            catch (_: Exception) {
                // The introduction is optional, including when device storage is full.
                // Do not mark it completed in memory as though the write succeeded.
                setState { copy(showIntroduction = false, saving = false) }
                feedback.show("Couldn't save your choice. The introduction may appear again next time.")
            }
        }
    }
}
