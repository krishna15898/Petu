package com.mrperfectlyfine.petu.core.sharing.ui

import androidx.lifecycle.viewModelScope
import com.mrperfectlyfine.petu.core.backup.AutoBackupScheduler
import com.mrperfectlyfine.petu.core.backup.BackupStateGate
import com.mrperfectlyfine.petu.core.backup.BackupStateException
import com.mrperfectlyfine.petu.core.datastore.profile.LocalProfile
import com.mrperfectlyfine.petu.core.datastore.profile.ProfileStore
import com.mrperfectlyfine.petu.core.ui.feedback.ActionFeedback
import com.mrperfectlyfine.petu.core.ui.mvi.PetuViewModel
import com.mrperfectlyfine.petu.core.sharing.data.model.SavedPerson
import com.mrperfectlyfine.petu.core.sharing.domain.NearbySharingNetwork
import com.mrperfectlyfine.petu.core.sharing.domain.PeopleRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch
import javax.inject.Inject

data class PeopleUiState(
    val profile: LocalProfile = LocalProfile(),
    val people: List<SavedPerson> = emptyList(),
    val onlineIds: Set<String> = emptySet(),
    val status: String = "Nearby sharing is off",
    val busy: Boolean = false,
    val error: String? = null,
)

sealed interface PeopleEffect {
    data class PersonSaved(val deviceId: String) : PeopleEffect
}

@HiltViewModel
class PeopleViewModel @Inject constructor(
    private val profiles: ProfileStore,
    private val sharing: PeopleRepository,
    private val network: NearbySharingNetwork,
    private val autoBackupScheduler: AutoBackupScheduler,
    private val feedback: ActionFeedback,
    private val stateGate: BackupStateGate,
) : PetuViewModel<PeopleUiState, PeopleEffect>(PeopleUiState()) {
    init {
        viewModelScope.launch {
            profiles.ensureDeviceId()
            combine(profiles.profile, sharing.people) { profile, people -> profile to people }.collect { (profile, people) ->
                setState { copy(profile = profile, people = people) }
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
        autoBackupScheduler.requestBackup()
        if (enabled) network.wakePending()
        feedback.show(if (enabled) "Nearby sharing enabled" else "Nearby sharing paused")
    }

    fun refreshNearby() { network.refreshDiscovery() }

    fun onPersonEditorOpened() = setState { copy(error = null) }

    fun savePerson(deviceId: String, nickname: String) = action {
        sharing.savePerson(deviceId, nickname)
        sendEffect(PeopleEffect.PersonSaved(deviceId))
        feedback.show("Person saved")
        network.wakePending()
    }

    fun forgetPerson(deviceId: String) = action {
        sharing.forgetPerson(deviceId)
        feedback.show("Person removed from saved people")
    }

    private fun action(block: suspend () -> Unit) {
        if (state.value.busy) return
        val generation = try { stateGate.captureCommandGeneration() }
        catch (blocked: BackupStateException) { setState { copy(error = blocked.message) }; return }
        setState { copy(busy = true, error = null) }
        viewModelScope.launch {
            try {
                stateGate.withStableState(expectedGeneration = generation) { block() }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (blocked: BackupStateException) {
                setState { copy(error = blocked.message) }
            } catch (_: Exception) {
                setState { copy(error = "Couldn't save that change. Please try again.") }
            } finally {
                setState { copy(busy = false) }
            }
        }
    }
}
