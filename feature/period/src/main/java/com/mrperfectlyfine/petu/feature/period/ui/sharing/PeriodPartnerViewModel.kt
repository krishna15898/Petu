package com.mrperfectlyfine.petu.feature.period.ui.sharing

import androidx.lifecycle.viewModelScope
import com.mrperfectlyfine.petu.core.backup.BackupStateException
import com.mrperfectlyfine.petu.core.backup.BackupStateGate
import com.mrperfectlyfine.petu.core.common.LocalDateSource
import com.mrperfectlyfine.petu.feature.period.ui.PeriodCommandToken
import com.mrperfectlyfine.petu.core.datastore.profile.ProfileStore
import com.mrperfectlyfine.petu.core.sharing.data.model.SavedPerson
import com.mrperfectlyfine.petu.core.sharing.domain.NearbySharingNetwork
import com.mrperfectlyfine.petu.core.sharing.domain.PeopleRepository
import com.mrperfectlyfine.petu.core.ui.mvi.PetuViewModel
import com.mrperfectlyfine.petu.feature.period.data.model.PeriodPartnerDelivery
import com.mrperfectlyfine.petu.feature.period.data.model.PeriodPartnerLink
import com.mrperfectlyfine.petu.feature.period.data.model.PeriodPartnerRecord
import com.mrperfectlyfine.petu.feature.period.domain.sharing.PeriodPartnerBody
import com.mrperfectlyfine.petu.feature.period.domain.sharing.PeriodPartnerRepository
import com.mrperfectlyfine.petu.feature.period.domain.sharing.PeriodPartnerTransfer
import com.mrperfectlyfine.petu.feature.period.domain.sharing.pendingOnThisDevice
import com.mrperfectlyfine.petu.feature.period.domain.sharing.wasInvitedByThisDevice
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch

data class PeriodPartnerUiState(
    val loaded: Boolean = false,
    val active: PeriodPartnerLink? = null,
    val people: List<SavedPerson> = emptyList(),
    val records: List<PeriodPartnerRecord> = emptyList(),
    val canShareHistory: Boolean = false,
    val trusted: Boolean = false,
    val nearbyStatus: String = "Nearby sharing is off",
    val previousRemovalPending: Boolean = false,
    val removalPending: Boolean = false,
    val pending: Boolean = false,
    val waitingForApproval: Boolean = false,
    val failure: String? = null,
    val busy: Boolean = false,
    val actionError: String? = null,
)

@HiltViewModel
class PeriodPartnerViewModel @Inject constructor(
    private val partners: PeriodPartnerRepository,
    private val network: NearbySharingNetwork,
    private val profiles: ProfileStore,
    people: PeopleRepository,
    private val stability: BackupStateGate,
    localDateSource: LocalDateSource,
) : PetuViewModel<PeriodPartnerUiState, Nothing>(PeriodPartnerUiState()) {
    val invitation = partners.incomingInvitation
    val localDay = localDateSource.current

    init {
        viewModelScope.launch {
            val ownDeviceId = profiles.ensureDeviceId()
            combine(partners.links, partners.records, partners.outbox, partners.sent) { links, records, outbox, sent ->
                val active = links.firstOrNull { it.isActive }
                val isInviter = active != null && outbox.wasInvitedByThisDevice(active.linkId)
                val waiting = outbox.pendingOnThisDevice(ownDeviceId, links)
                val removals = waiting.filter {
                    val body = PeriodPartnerTransfer.decode(it.payloadJson).body
                    body == PeriodPartnerBody.Unlink || (body is PeriodPartnerBody.Consent && !body.enabled)
                }
                PeriodPartnerUiState(
                    loaded = true, active = active,
                    canShareHistory = isInviter,
                    records = records.filter { active?.remoteSharing == true && it.linkId == active.linkId &&
                        !isInviter && it.contentJson != null },
                    pending = waiting.any { it.linkId == active?.linkId },
                    removalPending = removals.any { active == null || it.linkId == active.linkId },
                    previousRemovalPending = active != null && removals.any { it.linkId != active.linkId },
                    waitingForApproval = waiting.any { it.status == PeriodPartnerDelivery.FAILED && it.error == PeriodPartnerRepository.APPROVAL_REQUIRED },
                    failure = waiting.firstOrNull { it.status == PeriodPartnerDelivery.FAILED && it.error != PeriodPartnerRepository.APPROVAL_REQUIRED }?.error ?: sent.firstNotNullOfOrNull { if (active?.status == PeriodPartnerLink.ACCEPTED && it.linkId == active.linkId) it.error else null },
                )
            }.combine(people.people) { loaded, saved -> loaded.copy(
                people = saved.filter { it.isSaved },
                trusted = loaded.active?.let { link ->
                    link.localDeviceId == ownDeviceId && link.status !in listOf(PeriodPartnerLink.NEEDS_RELINK, PeriodPartnerLink.DISCONNECTED) &&
                        saved.any { it.deviceId == link.peerDeviceId && it.isSaved && it.publicKey == link.peerPublicKey }
                } ?: false,
            ) }.combine(network.status) { loaded, status -> loaded.copy(nearbyStatus = status) }.collect { loaded ->
                setState { loaded.copy(busy = busy, actionError = actionError) }
            }
        }
    }

    fun invite(peerId: String) = act { partners.invite(peerId) }
    fun accept() = state.value.active?.let { link -> act { partners.accept(link.linkId) } }
    fun decline() = state.value.active?.let { link -> act { partners.decline(link.linkId) } }
    fun answerInvitation(linkId: String, accepted: Boolean) = act {
        if (accepted) partners.accept(linkId) else partners.decline(linkId)
    }
    fun end() = state.value.active?.let { link -> act { partners.end(link.linkId) } }
    fun setSharing(enabled: Boolean) = state.value.active?.let { link -> act { partners.setSharing(link.linkId, enabled) } }
    fun clearActionError() = setState { copy(actionError = null) }

    fun retry() {
        setState { copy(actionError = null) }
        network.syncNow("period")
    }

    private fun act(block: suspend () -> Unit) {
        if (state.value.busy) return
        val command = try { PeriodCommandToken.capture(stability) }
            catch (e: BackupStateException) { setState { copy(actionError = e.message) }; return }
        setState { copy(busy = true, actionError = null) }
        viewModelScope.launch {
            try {
                command.run(block)
                setState { copy(busy = false) }
                network.wakePending()
            } catch (cancelled: CancellationException) { throw cancelled }
            catch (e: Exception) {
                setState { copy(busy = false, actionError = (e as? IllegalStateException)?.message?.takeIf { it.isNotBlank() } ?: "Couldn't update partner sharing. Please try again.") }
            }
        }
    }
}
