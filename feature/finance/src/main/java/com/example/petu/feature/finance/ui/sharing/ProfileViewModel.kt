package com.example.petu.feature.finance.ui.sharing

import android.net.Uri
import androidx.lifecycle.viewModelScope
import com.example.petu.core.datastore.profile.LocalProfile
import com.example.petu.core.datastore.profile.ProfileStore
import com.example.petu.core.ui.feedback.ActionFeedback
import com.example.petu.core.ui.mvi.PetuViewModel
import com.example.petu.feature.finance.domain.split.FinanceSplitNetwork
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import javax.inject.Inject

data class ProfileUiState(
    val profile: LocalProfile = LocalProfile(),
    val nameDraft: String = "",
    val photoDraft: String? = null,
    val nearbyDraft: Boolean = false,
    val loaded: Boolean = false,
    val busy: Boolean = false,
    val error: String? = null,
)

sealed interface ProfileEffect {
    data object Saved : ProfileEffect
}

@HiltViewModel
class ProfileViewModel @Inject constructor(
    private val profiles: ProfileStore,
    private val network: FinanceSplitNetwork,
    private val feedback: ActionFeedback,
) : PetuViewModel<ProfileUiState, ProfileEffect>(ProfileUiState()) {
    init {
        viewModelScope.launch {
            try {
                val profile = profiles.snapshot()
                setState {
                    copy(
                        profile = profile,
                        nameDraft = profile.name,
                        photoDraft = profile.photoBase64,
                        nearbyDraft = profile.nearbyEnabled,
                        loaded = true,
                    )
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                setState { copy(error = "Couldn't load your profile. Reopen this screen and try again.") }
            }
        }
    }

    fun onNameChanged(value: String) = setState {
        copy(nameDraft = value.filterNot(Char::isISOControl).take(40), error = null)
    }

    fun onNearbyChanged(value: Boolean) = setState { copy(nearbyDraft = value) }

    fun removePhoto() = setState { copy(photoDraft = null) }

    fun choosePhoto(uri: Uri) {
        if (state.value.busy) return
        setState { copy(busy = true, error = null) }
        viewModelScope.launch {
            try {
                val photo = profiles.preparePhoto(uri)
                setState { copy(photoDraft = photo) }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                setState { copy(error = "Couldn't use that photo. Choose another image.") }
            } finally {
                setState { copy(busy = false) }
            }
        }
    }

    fun save() {
        val current = state.value
        if (!current.loaded || current.busy || current.nameDraft.isBlank()) return
        setState { copy(busy = true, error = null) }
        viewModelScope.launch {
            try {
                profiles.saveProfile(current.nameDraft, current.photoDraft)
                profiles.setNearbyEnabled(current.nearbyDraft)
                if (current.nearbyDraft) network.syncNow()
                feedback.show("Profile saved")
                sendEffect(ProfileEffect.Saved)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                setState { copy(error = "Couldn't save your profile. Please try again.") }
            } finally {
                setState { copy(busy = false) }
            }
        }
    }
}
