package com.mrperfectlyfine.petu.feature.finance.domain.split

import com.mrperfectlyfine.petu.core.sharing.data.model.NearbyProfile
import com.mrperfectlyfine.petu.core.sharing.domain.NearbyDomainAdapter
import com.mrperfectlyfine.petu.core.sharing.domain.NearbyReceiveResult
import com.mrperfectlyfine.petu.core.sharing.domain.NearbyTransfer
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.map

@Singleton
class FinanceNearbyAdapter @Inject constructor(
    private val sharing: SharingRepository,
) : NearbyDomainAdapter {
    override val type = "split"
    override val changes = sharing.outbox.map { Unit }

    override suspend fun dueFor(peerId: String): List<NearbyTransfer> = buildList {
        sharing.dueFor(peerId).forEach { item ->
            try {
                val transfer = splitJson.decodeFromString(SplitTransfer.serializer(), item.payloadJson).also { it.validate() }
                require(transfer.transferId == item.transferId && transfer.recipientDeviceId == item.recipientDeviceId)
                add(NearbyTransfer(item.transferId, transfer.split.senderDeviceId, item.recipientDeviceId, item.payloadJson, transfer.digest()))
            } catch (cancelled: CancellationException) { throw cancelled }
            catch (_: Exception) { sharing.markFailed(item.transferId) }
        }
    }

    override suspend fun receive(sender: NearbyProfile, transferId: String, payloadJson: String): NearbyReceiveResult {
        val transfer = splitJson.decodeFromString(SplitTransfer.serializer(), payloadJson).also { it.validate() }
        require(transfer.transferId == transferId)
        val result = sharing.receiveSplit(sender, transfer)
        return NearbyReceiveResult(
            result.transferId, transfer.digest(), result.accepted,
            if (result.created) "Shared expense received from ${transfer.split.senderName}" else null,
        )
    }

    override suspend fun markDelivered(transferId: String) = sharing.markDelivered(transferId)
    override suspend fun markFailed(transferId: String, waitingForApproval: Boolean) = sharing.markFailed(transferId, waitingForApproval)
    override suspend fun blockForeignDelivery(transferId: String) {
        sharing.pendingSplit(transferId)?.let { sharing.blockForeignDelivery(it) }
    }
    override suspend fun retryFailed() = sharing.retryPending()
}
