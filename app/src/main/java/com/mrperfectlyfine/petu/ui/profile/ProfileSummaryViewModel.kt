package com.mrperfectlyfine.petu.ui.profile

import androidx.lifecycle.viewModelScope
import com.mrperfectlyfine.petu.core.datastore.profile.LocalProfile
import com.mrperfectlyfine.petu.core.datastore.profile.ProfileStore
import com.mrperfectlyfine.petu.core.ui.mvi.PetuViewModel
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.launch
import javax.inject.Inject

data class ProfileSummaryUiState(val profile: LocalProfile = LocalProfile())

@HiltViewModel
class ProfileSummaryViewModel @Inject constructor(
    profiles: ProfileStore,
) : PetuViewModel<ProfileSummaryUiState, Nothing>(ProfileSummaryUiState()) {
    init {
        viewModelScope.launch {
            profiles.ensureDeviceId()
            profiles.profile.collect { profile -> setState { copy(profile = profile) } }
        }
    }
}
