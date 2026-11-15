package com.mrperfectlyfine.petu.feature.period.domain.sharing

import com.mrperfectlyfine.petu.core.sharing.data.model.NearbyProfile
import com.mrperfectlyfine.petu.core.sharing.domain.NearbyDomainAdapter
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class PeriodNearbyAdapter @Inject constructor(private val partners: PeriodPartnerRepository) : NearbyDomainAdapter {
    override val type = "period"
    override val changes = partners.outbox.map { Unit }
    override suspend fun dueFor(peerId: String) = partners.dueFor(peerId)
    override suspend fun receive(sender: NearbyProfile, transferId: String, payloadJson: String) = partners.receive(sender, transferId, payloadJson)
    override suspend fun markDelivered(transferId: String) = partners.markDelivered(transferId)
    override suspend fun markFailed(transferId: String, waitingForApproval: Boolean) = partners.markFailed(transferId, waitingForApproval)
    override suspend fun blockForeignDelivery(transferId: String) = partners.blockForeignDelivery(transferId)
    override suspend fun peerApproved(peerId: String) = partners.peerApproved(peerId)
    override suspend fun retryFailed() = partners.retryFailed()
}
