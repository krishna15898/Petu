package com.example.petu.feature.finance.ui.sharing

import androidx.lifecycle.viewModelScope
import com.example.petu.core.datastore.profile.LocalProfile
import com.example.petu.core.datastore.profile.ProfileStore
import com.example.petu.core.ui.feedback.ActionFeedback
import com.example.petu.core.ui.mvi.PetuViewModel
import com.example.petu.feature.finance.data.model.PendingSplit
import com.example.petu.feature.finance.data.model.SavedPerson
import com.example.petu.feature.finance.domain.split.FinanceSplitNetwork
import com.example.petu.feature.finance.domain.split.SharingRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch
import javax.inject.Inject

data class PeopleUiState(
    val profile: LocalProfile = LocalProfile(),
    val people: List<SavedPerson> = emptyList(),
    val outbox: List<PendingSplit> = emptyList(),
    val onlineIds: Set<String> = emptySet(),
    val status: String = "Nearby sharing is off",
    val busy: Boolean = false,
    val error: String? = null,
)

private data class PeopleData(
    val profile: LocalProfile,
    val people: List<SavedPerson>,
    val outbox: List<PendingSplit>,
)

@HiltViewModel
class PeopleViewModel @Inject constructor(
    private val profiles: ProfileStore,
    private val sharing: SharingRepository,
    private val network: FinanceSplitNetwork,
    private val feedback: ActionFeedback,
) : PetuViewModel<PeopleUiState, Nothing>(PeopleUiState()) {
    init {
        viewModelScope.launch {
            profiles.ensureDeviceId()
            combine(profiles.profile, sharing.people, sharing.outbox, ::PeopleData).collect { data ->
                setState { copy(profile = data.profile, people = data.people, outbox = data.outbox) }
            }
        }
        viewModelScope.launch {
            combine(network.nearbyPeers, network.status) { peers, status -> peers to status }.collect { (peers, status) ->
                setState { copy(onlineIds = peers.map { it.id }.toSet(), status = status) }
            }
        }
        network.start()
    }

    fun toggleNearby(enabled: Boolean) = action {
        profiles.setNearbyEnabled(enabled)
        if (enabled) network.syncNow()
        feedback.show(if (enabled) "Nearby sharing enabled" else "Nearby sharing paused")
    }

    fun savePerson(deviceId: String, nickname: String) = action {
        sharing.savePerson(deviceId, nickname)
        feedback.show("Person saved")
        network.syncNow()
    }

    fun forgetPerson(deviceId: String) = action {
        sharing.forgetPerson(deviceId)
        feedback.show("Person removed from saved people")
    }

    fun retry() = action {
        sharing.retryPending()
        network.syncNow()
        feedback.show("Checking queued shares")
    }

    private fun action(block: suspend () -> Unit) {
        if (state.value.busy) return
        setState { copy(busy = true, error = null) }
        viewModelScope.launch {
            try {
                block()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                setState { copy(error = "Couldn't save that change. Please try again.") }
            } finally {
                setState { copy(busy = false) }
            }
        }
    }
}
