package com.mrperfectlyfine.petu.feature.finance.domain.split

import com.mrperfectlyfine.petu.feature.finance.data.model.ReceivedSplit
import com.mrperfectlyfine.petu.feature.finance.data.model.Txn
import com.mrperfectlyfine.petu.feature.finance.data.model.TxnSource

internal fun receivedRevisionFromSplit(raw: String?): ReceivedSplitRevision? = raw?.let {
    runCatching {
        val split = splitJson.decodeFromString(SplitInfo.serializer(), it).also { value -> value.validate() }
        ReceivedSplitRevision.from(split)
    }.getOrNull()
}

internal fun ReceivedSplitRevision.forReceipt(transferId: String): String? {
    val recipient = transferId.takeLast(36)
    if (recipient == senderDeviceId || recipient !in participantIds || transferIdFor(recipient) != transferId) return null
    return splitJson.encodeToString(ReceivedSplitRevision.serializer(), this)
}

/** Hydrate only the receipt matching the ledger's latest received revision. */
internal fun hydrateSplitReceiptRevisions(receipts: List<ReceivedSplit>, txns: List<Txn>): List<ReceivedSplit> {
    val revisions = txns.asSequence().filter { it.source == TxnSource.NEARBY_SPLIT }
        .associate { it.id to receivedRevisionFromSplit(it.splitInfoJson) }
    return receipts.map { receipt ->
        if (receipt.revisionJson != null) receipt else
            receipt.copy(revisionJson = revisions[receipt.txnId]?.forReceipt(receipt.transferId))
    }
}
