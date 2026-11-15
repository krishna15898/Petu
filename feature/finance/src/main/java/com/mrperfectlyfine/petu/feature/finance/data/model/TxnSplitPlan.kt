package com.mrperfectlyfine.petu.feature.finance.data.model

import kotlinx.serialization.Serializable
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

/** Compatibility with PR #94's recorded (not delivered) split plans. */
@Serializable
data class TxnSplitShare(val peerId: String, val displayName: String, val percent: Int)

@Serializable
data class TxnSplitPlan(val selfPercent: Int = 100, val peers: List<TxnSplitShare> = emptyList()) {
    val isSplit: Boolean get() = peers.isNotEmpty()
}

object TxnSplitCodec {
    private val json = Json { ignoreUnknownKeys = true }
    fun encode(plan: TxnSplitPlan?): String? = plan?.takeIf { it.isSplit }?.let { json.encodeToString(it) }
    fun decode(raw: String?): TxnSplitPlan? = raw?.takeIf { it.isNotBlank() }?.let {
        runCatching { json.decodeFromString<TxnSplitPlan>(it) }.getOrNull()
    }
}

/** Historical integer-percentage representation; live splits divide the money exactly. */
fun equalSplitPlan(peers: List<Pair<String, String>>): TxnSplitPlan {
    if (peers.isEmpty()) return TxnSplitPlan()
    require(peers.size <= 7)
    val percent = 100 / (peers.size + 1)
    return TxnSplitPlan(100 - percent * peers.size, peers.map { TxnSplitShare(it.first, it.second, percent) })
}
