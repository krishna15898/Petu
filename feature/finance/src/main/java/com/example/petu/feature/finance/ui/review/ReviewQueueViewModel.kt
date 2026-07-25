package com.example.petu.feature.finance.ui.review

import androidx.lifecycle.viewModelScope
import com.example.petu.core.ui.mvi.PetuViewModel
import com.example.petu.feature.finance.data.model.RawMessageRecord
import com.example.petu.feature.finance.data.model.RawMessageStatus
import com.example.petu.feature.finance.domain.repository.FinanceRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.launch
import javax.inject.Inject

data class ReviewQueueUiState(
    val items: List<RawMessageRecord> = emptyList(),
)

@HiltViewModel
class ReviewQueueViewModel @Inject constructor(
    private val repository: FinanceRepository,
) : PetuViewModel<ReviewQueueUiState, Nothing>(ReviewQueueUiState()) {

    init {
        viewModelScope.launch {
            repository.getPendingReviewMessages().collect { items -> setState { copy(items = items) } }
        }
    }

    /** Marks the message as not a transaction - doesn't create anything. Creating one happens via the existing txn editor. */
    fun onDismiss(id: Long) {
        viewModelScope.launch { repository.updateRawMessageResult(id, RawMessageStatus.DISMISSED, null) }
    }
}
