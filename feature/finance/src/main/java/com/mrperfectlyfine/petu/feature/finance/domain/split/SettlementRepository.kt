package com.mrperfectlyfine.petu.feature.finance.domain.split

import androidx.room.withTransaction
import com.mrperfectlyfine.petu.core.backup.AutoBackupScheduler
import com.mrperfectlyfine.petu.core.backup.BackupStateGate
import com.mrperfectlyfine.petu.feature.finance.data.db.FinanceDatabase
import com.mrperfectlyfine.petu.feature.finance.data.model.Direction
import com.mrperfectlyfine.petu.feature.finance.data.model.SettledShare
import com.mrperfectlyfine.petu.feature.finance.data.model.SplitSettlement
import com.mrperfectlyfine.petu.feature.finance.data.model.Txn
import com.mrperfectlyfine.petu.feature.finance.data.model.TxnSource
import kotlinx.coroutines.flow.combine
import java.math.BigInteger
import java.util.UUID
import javax.inject.Inject

internal data class OpenShare(val transactionId: Long, val share: SettledShare)

internal data class FriendBalance(val peerId: String, val peerName: String, val entries: List<OpenShare>) {
    val net: BigInteger get() = entries.fold(BigInteger.ZERO) { total, entry -> total + entry.share.difference }
}

internal data class Settlements(val balances: List<FriendBalance>, val history: List<SplitSettlement>)

internal class SettlementRepository @Inject constructor(
    private val db: FinanceDatabase,
    private val gate: BackupStateGate,
    private val backups: AutoBackupScheduler,
) {
    val history = db.settlementDao().observe()
    val state = combine(db.txnDao().observeSplitTxns(), history) { transactions, history ->
        Settlements(friendBalances(transactions, history), history)
    }

    fun captureGeneration() = gate.captureCommandGeneration()

    suspend fun settle(reviewed: FriendBalance, generation: Long) = gate.withStableState(generation) {
        db.withTransaction {
            val latest = friendBalances(db.txnDao().splitSnapshot(), db.settlementDao().snapshot())
                .firstOrNull { it.peerId == reviewed.peerId }
            check(latest == reviewed) { "This balance changed. Review the updated splits before settling." }
            db.settlementDao().insert(SplitSettlement(
                peerId = reviewed.peerId,
                peerName = reviewed.peerName,
                recordedAtEpochMs = System.currentTimeMillis(),
                shares = reviewed.entries.map { it.share },
            ))
        }
        backups.requestBackup()
    }

    suspend fun undo(row: SplitSettlement, generation: Long) = gate.withStableState(generation) {
        db.withTransaction {
            check(db.settlementDao().latestFor(row.peerId) == row) { "Only the latest settlement for each friend can be undone." }
            db.settlementDao().delete(row.id)
        }
        backups.requestBackup()
    }
}

internal fun friendBalances(transactions: List<Txn>, history: List<SplitSettlement>): List<FriendBalance> {
    // Read the last reviewed allocation for each share, keyed independently of the local row ID.
    val previousByGroup = mutableMapOf<String, MutableMap<String, Pair<Long, String>>>()
    history.sortedBy { it.id }.forEach { record ->
        record.shares.forEach { share ->
            previousByGroup.getOrPut(share.groupId, ::mutableMapOf)[record.peerId] = share.currentMinor to record.peerName
        }
    }

    val entriesByPeer = linkedMapOf<String, MutableList<OpenShare>>()
    val peerNames = mutableMapOf<String, String>()
    for (txn in transactions.sortedWith(compareByDescending<Txn> { it.occurredAt }.thenByDescending { it.id })) {
        val split = txn.splitInfoOrNull() ?: continue
        if (txn.splitGroupId != split.groupId || txn.direction != Direction.DEBIT || txn.currency != "INR") continue
        val current = if (txn.source == TxnSource.NEARBY_SPLIT) {
            mapOf(split.senderDeviceId to (-txn.amountMinor to split.senderName))
        } else {
            split.participants.drop(1).associate { it.deviceId to (it.amountMinor to it.name) }
        }
        val previous = previousByGroup[split.groupId].orEmpty()
        for (peer in current.keys + previous.keys) {
            val before = previous[peer]?.first ?: 0L
            val after = current[peer]?.first ?: 0L
            if (before == after) continue
            peerNames.putIfAbsent(peer, current[peer]?.second ?: previous.getValue(peer).second)
            entriesByPeer.getOrPut(peer, ::mutableListOf).add(OpenShare(
                txn.id, SettledShare(split.groupId, txn.merchant, txn.occurredAt.toEpochMilli(), before, after),
            ))
        }
    }
    return entriesByPeer.map { (peer, entries) -> FriendBalance(peer, peerNames.getValue(peer), entries) }
        .sortedWith(compareBy<FriendBalance> { it.peerName.lowercase() }.thenBy { it.peerId })
}

internal fun validateSettlements(history: List<SplitSettlement>) {
    fun validId(id: String) = UUID.fromString(id).toString() == id
    require(history.map { it.id }.distinct().size == history.size) { "Duplicate settlement IDs in backup." }
    val reviewed = mutableMapOf<Pair<String, String>, Long>()
    history.sortedBy { it.id }.forEach { row ->
        require(row.id > 0 && row.recordedAtEpochMs >= 0 && validId(row.peerId))
        require(row.peerName.isNotBlank() && row.peerName.length <= 40 && row.peerName.none(Char::isISOControl))
        require(row.shares.isNotEmpty() && row.shares.map { it.groupId }.distinct().size == row.shares.size)
        row.shares.forEach { share ->
            require(validId(share.groupId) && share.priorMinor != share.currentMinor)
            val key = row.peerId to share.groupId
            require((reviewed[key] ?: 0L) == share.priorMinor) { "Invalid settlement history in backup." }
            reviewed[key] = share.currentMinor
        }
    }
}
