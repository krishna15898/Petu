package com.example.petu.feature.finance.data.model

import kotlinx.serialization.Serializable
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

@Serializable
data class TxnSplitShare(
    val peerId: String,
    val displayName: String,
    val percent: Int,
)

@Serializable
data class TxnSplitPlan(
    val selfPercent: Int = 100,
    val peers: List<TxnSplitShare> = emptyList(),
) {
    val isSplit: Boolean get() = peers.isNotEmpty()
}

object TxnSplitCodec {
    private val json = Json { ignoreUnknownKeys = true }

    fun encode(plan: TxnSplitPlan?): String? =
        plan?.takeIf { it.isSplit }?.let { json.encodeToString(it) }

    fun decode(raw: String?): TxnSplitPlan? =
        raw?.takeIf { it.isNotBlank() }?.let { encoded ->
            runCatching { json.decodeFromString<TxnSplitPlan>(encoded) }.getOrNull()
        }
}

/**
 * Equal-split helper kept pure for unit testing.
 * Any integer remainder stays with the payer ("You") so peer shares never exceed 100%.
 */
fun equalSplitPlan(peers: List<Pair<String, String>>): TxnSplitPlan {
    if (peers.isEmpty()) return TxnSplitPlan()
    val participantCount = peers.size + 1
    val peerPercent = 100 / participantCount
    val peerTotal = peerPercent * peers.size
    return TxnSplitPlan(
        selfPercent = 100 - peerTotal,
        peers = peers.map { (id, name) ->
            TxnSplitShare(peerId = id, displayName = name, percent = peerPercent)
        },
    )
}
