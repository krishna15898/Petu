package com.example.petu.ui.profile

import androidx.lifecycle.viewModelScope
import com.example.petu.core.datastore.profile.LocalProfile
import com.example.petu.core.datastore.profile.ProfileStore
import com.example.petu.core.ui.mvi.PetuViewModel
import com.example.petu.feature.finance.domain.split.SharingRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch
import javax.inject.Inject

data class ProfileSummaryUiState(
    val profile: LocalProfile = LocalProfile(),
    val pendingShares: Int = 0,
    val savedPeople: Int = 0,
)

@HiltViewModel
class ProfileSummaryViewModel @Inject constructor(
    profiles: ProfileStore,
    sharing: SharingRepository,
) : PetuViewModel<ProfileSummaryUiState, Nothing>(ProfileSummaryUiState()) {
    init {
        viewModelScope.launch {
            profiles.ensureDeviceId()
            combine(profiles.profile, sharing.people, sharing.outbox) { profile, people, outbox ->
                ProfileSummaryUiState(
                    profile = profile,
                    pendingShares = outbox.count { it.status == "PENDING" },
                    savedPeople = people.count { it.isSaved },
                )
            }.collect { state -> setState { state } }
        }
    }
}
