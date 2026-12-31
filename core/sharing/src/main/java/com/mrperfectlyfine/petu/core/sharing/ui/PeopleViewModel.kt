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
import com.mrperfectlyfine.petu.core.sharing.domain.NearbyPeer
import com.mrperfectlyfine.petu.core.sharing.domain.NearbyNfcTap
import com.mrperfectlyfine.petu.core.sharing.domain.BluetoothAvailability
import com.mrperfectlyfine.petu.core.sharing.domain.PeopleRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch
import javax.inject.Inject

data class PeopleUiState(
    val profile: LocalProfile = LocalProfile(),
    val people: List<SavedPerson> = emptyList(),
    val nearbyPeople: Map<String, NearbyPeer> = emptyMap(),
    val recentNfcPeer: NearbyPeer? = null,
    val wifi: String = "Wi-Fi paused",
    val bluetooth: BluetoothAvailability = BluetoothAvailability.PAUSED,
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
    internal val nfcTap: NearbyNfcTap,
) : PetuViewModel<PeopleUiState, PeopleEffect>(PeopleUiState()) {
    init {
        viewModelScope.launch {
            profiles.ensureDeviceId()
            combine(profiles.profile, sharing.people) { profile, people -> profile to people }.collect { (profile, people) ->
                setState { copy(profile = profile, people = people) }
            }
        }
        viewModelScope.launch {
            combine(network.nearbyPeers, network.recentNfcPeer, network.status, network.wifiStatus, network.bluetoothStatus) { peers, nfc, status, wifi, bluetooth ->
                PeopleConnections(peers.associateBy { it.id }, nfc?.peer, status, wifi, bluetooth)
            }.collect { connection ->
                setState {
                    copy(
                        nearbyPeople = connection.people, recentNfcPeer = connection.nfcPeer,
                        status = connection.status, wifi = connection.wifi, bluetooth = connection.bluetooth,
                    )
                }
            }
        }
    }

    fun toggleNearby(enabled: Boolean) = action {
        profiles.setNearbyEnabled(enabled)
        autoBackupScheduler.requestBackup()
        if (enabled) network.wakePending()
        feedback.show(if (enabled) "Nearby sharing enabled" else "Nearby sharing paused")
    }

    fun refreshNearby() { network.refreshDiscovery() }

    fun recheckBluetooth() { network.recheckBluetooth() }

    fun onPersonEditorOpened() = setState { copy(error = null) }

    fun savePerson(deviceId: String, nickname: String, editing: Boolean = false) = action {
        if (editing) {
            sharing.renameSavedPerson(deviceId, nickname)
            feedback.show("Nickname saved")
        } else {
            sharing.savePerson(deviceId, nickname)
            feedback.show("Person saved")
            network.wakePending()
        }
        sendEffect(PeopleEffect.PersonSaved(deviceId))
    }

    fun forgetPerson(deviceId: String) = action {
        sharing.forgetPerson(deviceId)
        network.forgetNfcSighting(deviceId)
        feedback.show("Person removed")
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

private data class PeopleConnections(
    val people: Map<String, NearbyPeer>,
    val nfcPeer: NearbyPeer?,
    val status: String,
    val wifi: String,
    val bluetooth: BluetoothAvailability,
)
