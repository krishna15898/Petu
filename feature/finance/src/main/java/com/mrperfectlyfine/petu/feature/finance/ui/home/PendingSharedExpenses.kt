package com.mrperfectlyfine.petu.feature.finance.ui.home

import com.mrperfectlyfine.petu.feature.finance.data.model.PendingSplit
import com.mrperfectlyfine.petu.feature.finance.data.model.Txn
import com.mrperfectlyfine.petu.feature.finance.domain.split.SplitTransfer
import com.mrperfectlyfine.petu.feature.finance.domain.split.splitInfoOrNull
import com.mrperfectlyfine.petu.feature.finance.domain.split.splitJson

data class PendingSharedExpense(val txn: Txn, val deliveries: List<PendingSplit>)

/** Only current, positive recipient shares are user-facing pending transactions.
 * Clearing deliveries remain in the outbox so removal can reach an earlier peer. */
internal fun pendingSharedExpenses(txns: List<Txn>, outbox: List<PendingSplit>): List<PendingSharedExpense> =
    txns.mapNotNull { txn ->
        val split = txn.splitInfoOrNull() ?: return@mapNotNull null
        val recipients = split.participants.filter { it.included && it.amountMinor > 0 && it.deviceId != split.senderDeviceId }
            .map { it.deviceId }.toSet()
        val pending = outbox.filter { item ->
            item.groupId == split.groupId && item.status != "DELIVERED" && item.recipientDeviceId in recipients &&
                runCatching {
                    val transfer = splitJson.decodeFromString(SplitTransfer.serializer(), item.payloadJson)
                    transfer.validate()
                    transfer.split.participants.any { it.deviceId == item.recipientDeviceId && it.included && it.amountMinor > 0 }
                }.getOrDefault(false)
        }
        pending.takeIf { it.isNotEmpty() }?.let { PendingSharedExpense(txn, it) }
    }
