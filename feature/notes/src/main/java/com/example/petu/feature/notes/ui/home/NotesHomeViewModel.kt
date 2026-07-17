package com.example.petu.feature.notes.ui.home

import androidx.lifecycle.viewModelScope
import com.example.petu.core.ui.mvi.PetuViewModel
import com.example.petu.feature.notes.data.model.Note
import com.example.petu.feature.notes.domain.repository.NotesRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.launch
import javax.inject.Inject

data class NotesHomeUiState(
    val pinned: List<Note> = emptyList(),
    val others: List<Note> = emptyList(),
    val searchQuery: String = "",
    val isSearching: Boolean = false,
)

@OptIn(FlowPreview::class, ExperimentalCoroutinesApi::class)
@HiltViewModel
class NotesHomeViewModel @Inject constructor(
    private val repository: NotesRepository,
) : PetuViewModel<NotesHomeUiState, Nothing>(NotesHomeUiState()) {

    private val searchQuery = MutableStateFlow("")

    init {
        viewModelScope.launch {
            searchQuery
                .debounce(300)
                .distinctUntilChanged()
                .flatMapLatest { query -> repository.search(query) }
                .collect { notes ->
                    val searching = searchQuery.value.isNotBlank()
                    setState {
                        copy(
                            pinned = if (searching) emptyList() else notes.filter { it.isPinned },
                            others = if (searching) notes else notes.filterNot { it.isPinned },
                            isSearching = searching,
                        )
                    }
                }
        }
    }

    fun onSearchQueryChanged(query: String) {
        setState { copy(searchQuery = query) }
        searchQuery.value = query
    }
}
