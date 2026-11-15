package com.mrperfectlyfine.petu.core.sharing.domain

import com.mrperfectlyfine.petu.core.sharing.data.model.NearbyProfile
import kotlinx.coroutines.flow.Flow

/** An immutable domain delivery. Domain adapters validate their payload before returning it. */
data class NearbyTransfer(
    val transferId: String,
    val senderDeviceId: String,
    val recipientDeviceId: String,
    val payloadJson: String,
    val digest: String,
)

/** A transport ACK means the message was stored, not that a partner accepted an invitation. */
data class NearbyReceiveResult(
    val transferId: String,
    val digest: String,
    val acknowledged: Boolean,
    val userMessage: String? = null,
)

interface NearbyDomainAdapter {
    val type: String
    val changes: Flow<Unit>
    suspend fun dueFor(peerId: String): List<NearbyTransfer>
    suspend fun receive(sender: NearbyProfile, transferId: String, payloadJson: String): NearbyReceiveResult
    suspend fun markDelivered(transferId: String)
    suspend fun markFailed(transferId: String, waitingForApproval: Boolean)
    suspend fun blockForeignDelivery(transferId: String)
    /** A fresh authenticated peer approval may resume setup waits, never network failures. */
    suspend fun peerApproved(peerId: String) = Unit
    suspend fun retryFailed()
}
