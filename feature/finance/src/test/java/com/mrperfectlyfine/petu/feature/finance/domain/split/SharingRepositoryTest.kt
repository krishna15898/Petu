package com.mrperfectlyfine.petu.feature.finance.domain.split

import android.content.Context
import androidx.room.Room
import com.mrperfectlyfine.petu.core.backup.AutoBackupScheduler
import com.mrperfectlyfine.petu.core.backup.BackupStateGate
import com.mrperfectlyfine.petu.core.sharing.data.model.NearbyProfile
import com.mrperfectlyfine.petu.core.sharing.domain.PeopleRepository
import com.mrperfectlyfine.petu.core.datastore.profile.LocalProfile
import com.mrperfectlyfine.petu.core.datastore.profile.ProfileStore
import com.mrperfectlyfine.petu.feature.finance.data.db.FinanceDatabase
import com.mrperfectlyfine.petu.feature.finance.data.model.*
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.kotlin.mock
import org.mockito.kotlin.whenever
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.time.Instant
import java.util.UUID

/** Executes production Room transactions on Android 10, not a reimplementation of the ledger. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29], manifest = Config.NONE)
class SharingRepositoryTest {
    private fun testPublicKey(seed: Int): String =
        java.util.Base64.getEncoder().encodeToString(ByteArray(91) { (it + seed).toByte() })
    private val databases = mutableListOf<FinanceDatabase>()
    private val context: Context get() = RuntimeEnvironment.getApplication()
    private val senderId = "00000000-0000-0000-0000-000000000001"
    private val receiverId = "00000000-0000-0000-0000-000000000002"
    private val sender = NearbyProfile(senderId, "Krishna", publicKey = testPublicKey(1))
    private val receiver = NearbyProfile(receiverId, "Rahul", publicKey = testPublicKey(2))

    private suspend fun store(id: String, name: String): Pair<FinanceDatabase, SharingRepository> {
        val db = Room.inMemoryDatabaseBuilder(context, FinanceDatabase::class.java).allowMainThreadQueries().build()
        databases.add(db)
        val profiles = mock<ProfileStore>()
        whenever(profiles.snapshot()).thenReturn(LocalProfile(id, name, null, true))
        whenever(profiles.ensureDeviceId()).thenReturn(id)
        val scheduler = mock<AutoBackupScheduler>()
        val gate = BackupStateGate(context)
        return db to SharingRepository(db, profiles, scheduler, PeopleRepository(db.peopleDao(), profiles, scheduler, gate), gate)
    }
    private fun transaction() = Txn(amountMinor = 33_920, direction = Direction.DEBIT, merchant = "Dinner",
        category = Category.OTHER, occurredAt = Instant.parse("2026-09-19T10:00:00Z"), sourceMessageBody = "Original transaction notification")
    private suspend fun prepare(): Triple<Pair<FinanceDatabase, SharingRepository>, Pair<FinanceDatabase, SharingRepository>, SplitTransfer> {
        val from = store(senderId, sender.name)
        val to = store(receiverId, receiver.name)
        from.second.remember(receiver)
        from.second.savePerson(receiverId, "Rahul's private nickname")
        to.second.remember(sender)
        to.second.savePerson(senderId, "Friend")
        from.second.queueSplit(transaction(), listOf(receiverId))
        val item = from.first.sharingDao().outboxSnapshot().single()
        return Triple(from, to, splitJson.decodeFromString(SplitTransfer.serializer(), item.payloadJson))
    }

    @After fun close() { databases.forEach { it.close() } }

    @Test fun `offline queue halves sender immediately and excludes private nicknames`() = runBlocking {
        val (from, _, transfer) = prepare()
        val txn = from.first.txnDao().getAllSnapshot().single()
        assertEquals(16_960L, txn.amountMinor)
        assertEquals(33_920L, txn.originalAmountMinor)
        assertEquals("PENDING", from.first.sharingDao().outboxSnapshot().single().status)
        assertEquals("Rahul", transfer.split.participants.last().name)
        assertEquals("Original transaction notification", transfer.sourceMessageBody)
        val delivery = FinanceNearbyAdapter(from.second).dueFor(receiverId).single()
        assertEquals(from.first.sharingDao().outboxSnapshot().single().payloadJson, delivery.payloadJson)
        assertEquals(transfer.digest(), delivery.digest)
        assertEquals(senderId, delivery.senderDeviceId)
        assertEquals(receiverId, delivery.recipientDeviceId)
    }

    @Test fun `exact amount split persists the entered paise and marks amount mode`() = runBlocking {
        val (db, repo) = store(senderId, sender.name)
        repo.remember(receiver)
        repo.savePerson(receiverId, "")

        repo.queueSplit(
            input = transaction(),
            recipientIds = listOf(receiverId),
            customAmountsMinor = listOf(20_000L, 13_920L),
        )

        val txn = db.txnDao().getAllSnapshot().single()
        val info = txn.splitInfoOrNull()!!
        assertEquals(20_000L, txn.amountMinor)
        assertNull(info.allocationPercents)
        assertEquals(listOf(20_000L, 13_920L), info.participants.map { it.amountMinor })
        assertEquals(33_920L, info.participants.sumOf { it.amountMinor })
    }

    @Test fun `editing a split by exact amount creates a replay safe revision`() = runBlocking {
        val (from, to, firstTransfer) = prepare()
        to.second.receiveSplit(sender, firstTransfer)
        from.second.markDelivered(firstTransfer.transferId)

        val senderTxn = from.first.txnDao().getAllSnapshot().single()
        from.second.editSplit(
            input = senderTxn,
            customAmountsMinor = listOf(10_000L, 23_920L),
        )

        val edited = from.first.txnDao().getAllSnapshot().single()
        val info = edited.splitInfoOrNull()!!
        assertEquals(2, info.revision)
        assertNull(info.allocationPercents)
        assertEquals(listOf(10_000L, 23_920L), info.participants.map { it.amountMinor })

        val transfer = from.first.sharingDao().outboxSnapshot()
            .map { splitJson.decodeFromString(SplitTransfer.serializer(), it.payloadJson) }
            .single { it.split.revision == 2 }
        to.second.receiveSplit(sender, transfer)
        assertEquals(23_920L, to.first.txnDao().getAllSnapshot().single().amountMinor)
    }

    @Test fun `custom category stays backward compatible on split wire payload`() = runBlocking {
        val from = store(senderId, sender.name)
        val to = store(receiverId, receiver.name)
        from.second.remember(receiver)
        from.second.savePerson(receiverId, "")
        to.second.remember(sender)
        to.second.savePerson(senderId, "")

        from.second.queueSplit(
            transaction().copy(customCategory = "Gifts"),
            listOf(receiverId),
        )

        val transfer = from.first.sharingDao().outboxSnapshot()
            .map { splitJson.decodeFromString(SplitTransfer.serializer(), it.payloadJson) }
            .single()
        assertEquals(Category.OTHER.name, transfer.category)
        assertEquals("Gifts", transfer.customCategory)

        to.second.receiveSplit(sender, transfer)
        val received = to.first.txnDao().getAllSnapshot().single()
        assertEquals(Category.OTHER, received.category)
        assertEquals("Gifts", received.customCategory)
    }

    @Test fun `editing sender metadata refreshes only pending delivery payloads`() = runBlocking {
        val (from, _, transfer) = prepare()
        val originalTxn = from.first.txnDao().getAllSnapshot().single()
        val updatedTxn = originalTxn.copy(
            merchant = "Updated dinner",
            category = Category.FOOD_DELIVERY,
            occurredAt = Instant.parse("2026-09-20T12:30:00Z"),
        )

        from.second.refreshPendingSplitMetadata(updatedTxn)
        val pending = from.first.sharingDao().outboxSnapshot().single()
        val refreshed = splitJson.decodeFromString(SplitTransfer.serializer(), pending.payloadJson)
        assertEquals("Updated dinner", refreshed.merchant)
        assertEquals(Category.FOOD_DELIVERY.name, refreshed.category)
        assertEquals(updatedTxn.occurredAt.toEpochMilli(), refreshed.occurredAtEpochMs)

        from.second.markDelivered(transfer.transferId)
        from.second.refreshPendingSplitMetadata(updatedTxn.copy(merchant = "Should not resend"))
        val delivered = from.first.sharingDao().outboxSnapshot().single()
        val deliveredPayload = splitJson.decodeFromString(SplitTransfer.serializer(), delivered.payloadJson)
        assertEquals("Updated dinner", deliveredPayload.merchant)
        assertEquals("DELIVERED", delivered.status)
    }

    @Test fun `sender edit does not mutate a transfer after delivery was attempted`() = runBlocking {
        val (from, _, transfer) = prepare()
        val originalTxn = from.first.txnDao().getAllSnapshot().single()

        from.second.markFailed(transfer.transferId)
        from.second.refreshPendingSplitMetadata(
            originalTxn.copy(
                merchant = "Local edit after attempt",
                category = Category.FOOD_DELIVERY,
            ),
        )

        val item = from.first.sharingDao().outboxSnapshot().single()
        val unchanged = splitJson.decodeFromString(SplitTransfer.serializer(), item.payloadJson)
        assertEquals("Dinner", unchanged.merchant)
        assertEquals(Category.OTHER.name, unchanged.category)
        assertTrue(item.attempts > 0)
    }

    @Test fun `lost acknowledgement and concurrent retries never duplicate the recipient`() = runBlocking {
        val (from, to, transfer) = prepare()
        val results = coroutineScope { (1..6).map { async { to.second.receiveSplit(sender, transfer) } }.awaitAll() }
        assertEquals(1, results.count { it.created })
        assertEquals(16_960L, to.first.txnDao().getAllSnapshot().single().amountMinor)
        assertEquals(1, to.first.sharingDao().receiptSnapshot().size)
        assertEquals("PENDING", from.first.sharingDao().outboxSnapshot().single().status)
        from.second.markDelivered(transfer.transferId)
        assertEquals("DELIVERED", from.first.sharingDao().outboxSnapshot().single().status)
        assertEquals(16_960L, from.first.txnDao().getAllSnapshot().single().amountMinor)
    }

    @Test fun `editing split creates a revision and updates the receiver share`() = runBlocking {
        val (from, to, firstTransfer) = prepare()
        to.second.receiveSplit(sender, firstTransfer)
        from.second.markDelivered(firstTransfer.transferId)

        val senderTxn = from.first.txnDao().getAllSnapshot().single()
        from.second.editSplit(senderTxn, listOf(60, 40))
        val editedSender = from.first.txnDao().getAllSnapshot().single()
        val senderInfo = editedSender.splitInfoOrNull()!!
        assertEquals(2, senderInfo.revision)
        assertEquals(1, senderInfo.editHistory.size)
        assertEquals(listOf(60, 40), senderInfo.allocationPercents)
        assertEquals(20_352L, editedSender.amountMinor)

        val secondTransfer = from.first.sharingDao().outboxSnapshot()
            .map { splitJson.decodeFromString(SplitTransfer.serializer(), it.payloadJson) }
            .single { it.split.revision == 2 }
        assertNotEquals(firstTransfer.transferId, secondTransfer.transferId)
        to.second.receiveSplit(sender, secondTransfer)

        val received = to.first.txnDao().getAllSnapshot().single()
        assertEquals(13_568L, received.amountMinor)
        assertEquals(2, received.splitInfoOrNull()!!.revision)
        assertEquals(
            transaction().occurredAt.toEpochMilli(),
            received.originalOccurredAtEpochMs,
        )
    }

    @Test fun `removing a participant clears their received share and survives replays and readding`() = runBlocking {
        val (from, to, first) = prepare()
        to.second.receiveSplit(sender, first)
        val original = from.first.txnDao().getAllSnapshot().single()
        from.second.editSplit(original, listOf(100, 0), includedParticipantIds = setOf(senderId))
        val removedTxn = from.first.txnDao().getAllSnapshot().single()
        val removed = removedTxn.splitInfoOrNull()!!
        assertFalse(removed.participants.last().included)
        assertEquals(33_920L, removedTxn.amountMinor)
        assertTrue(removed.editHistory.single().participants.last().included)
        val removal = splitJson.decodeFromString(SplitTransfer.serializer(), from.first.sharingDao().outboxSnapshot().single().payloadJson)
        to.second.receiveSplit(sender, removal)
        assertFalse(to.second.receiveSplit(sender, removal).created)
        to.second.receiveSplit(sender, first)
        val received = to.first.txnDao().getAllSnapshot().single()
        assertEquals(0L, received.amountMinor)
        assertFalse(received.splitInfoOrNull()!!.participants.last().included)
        assertEquals(2, received.splitInfoOrNull()!!.revision)

        from.second.editSplit(removedTxn, customAmountsMinor = listOf(0L, 33_920L), includedParticipantIds = setOf(senderId, receiverId))
        val restored = from.first.txnDao().getAllSnapshot().single()
        assertEquals(0L, restored.amountMinor)
        val revision3 = splitJson.decodeFromString(SplitTransfer.serializer(), from.first.sharingDao().outboxSnapshot().single().payloadJson)
        to.second.receiveSplit(sender, revision3)
        assertEquals(33_920L, to.first.txnDao().getAllSnapshot().single().amountMinor)
        assertTrue(restored.splitInfoOrNull()!!.participants.last().included)
    }

    @Test fun `zero share removes the recipient and cannot be reselected without a positive share`() = runBlocking {
        val (from, _, _) = prepare()
        val original = from.first.txnDao().getAllSnapshot().single()
        from.second.editSplit(original, listOf(100, 0))
        val zero = from.first.txnDao().getAllSnapshot().single()
        assertFalse(zero.splitInfoOrNull()!!.participants.last().included)
        assertEquals(2, zero.splitInfoOrNull()!!.revision)
        val pending = from.first.sharingDao().outboxSnapshot()
        assertTrue(runCatching { from.second.editSplit(zero, listOf(100, 0), includedParticipantIds = setOf(senderId, receiverId)) }.isFailure)
        assertTrue(runCatching { from.second.editSplit(zero, listOf(100, 0), includedParticipantIds = emptySet()) }.isFailure)
        assertEquals(pending, from.first.sharingDao().outboxSnapshot())
        assertEquals(2, from.first.txnDao().getAllSnapshot().single().splitInfoOrNull()!!.revision)
    }

    @Test fun `first seen removal acknowledges without an expense and blocks delayed originals until readded`() = runBlocking {
        val (from, to, first) = prepare()
        from.second.editSplit(from.first.txnDao().getAllSnapshot().single(), listOf(100, 0), includedParticipantIds = setOf(senderId))
        val removal = splitJson.decodeFromString(SplitTransfer.serializer(), from.first.sharingDao().outboxSnapshot().single().payloadJson)
        val result = to.second.receiveSplit(sender, removal)
        assertTrue(result.accepted)
        assertFalse(result.created)
        assertTrue(to.first.txnDao().getAllSnapshot().isEmpty())
        assertEquals(0L, to.first.sharingDao().receipt(removal.transferId)!!.txnId)
        assertNotNull(to.first.sharingDao().receipt(removal.transferId)!!.revisionJson)
        assertFalse(to.second.receiveSplit(sender, removal).created)
        assertFalse(to.second.receiveSplit(sender, first).created)
        assertTrue(to.first.txnDao().getAllSnapshot().isEmpty())
        from.second.editSplit(from.first.txnDao().getAllSnapshot().single(), listOf(50, 50), includedParticipantIds = setOf(senderId, receiverId))
        val readded = splitJson.decodeFromString(SplitTransfer.serializer(), from.first.sharingDao().outboxSnapshot().single().payloadJson)
        assertTrue(to.second.receiveSplit(sender, readded).created)
        assertEquals(16_960L, to.first.txnDao().getAllSnapshot().single().amountMinor)
        assertFalse(to.second.receiveSplit(sender, removal).created)
        assertEquals(16_960L, to.first.txnDao().getAllSnapshot().single().amountMinor)
    }

    @Test fun `later edits preserve a failed removal without sending future details to excluded people`() = runBlocking {
        val (from, _, _) = prepare()
        from.second.editSplit(from.first.txnDao().getAllSnapshot().single(), listOf(100, 0), includedParticipantIds = setOf(senderId))
        val removal = from.first.sharingDao().outboxSnapshot().single()
        from.second.refreshPendingSplitMetadata(from.first.txnDao().getAllSnapshot().single().copy(merchant = "Private after removal"))
        assertEquals(removal, from.first.sharingDao().pending(removal.transferId))
        from.second.markFailed(removal.transferId)
        val failed = from.first.sharingDao().pending(removal.transferId)!!
        from.second.editSplit(from.first.txnDao().getAllSnapshot().single(), customAmountsMinor = listOf(33_920L, 0L))
        val latest = from.first.txnDao().getAllSnapshot().single()
        from.second.refreshPendingSplitMetadata(latest.copy(merchant = "Private later title"))
        assertEquals(3, latest.splitInfoOrNull()!!.revision)
        assertEquals(listOf(failed), from.first.sharingDao().outboxSnapshot())
        assertTrue(from.second.dueFor(receiverId).isEmpty())
        from.second.retryPending()
        val retry = from.second.dueFor(receiverId).single()
        assertEquals(removal.payloadJson, retry.payloadJson)
    }

    @Test fun `new zero self share is stored and delivered without inflating the total`() = runBlocking {
        val (db, repo) = store(senderId, sender.name)
        repo.remember(receiver); repo.savePerson(receiverId, "")
        repo.queueSplit(transaction(), listOf(receiverId), customAmountsMinor = listOf(0L, 33_920L))
        val txn = db.txnDao().getAllSnapshot().single()
        assertEquals(0L, txn.amountMinor)
        assertEquals(listOf(0L, 33_920L), txn.splitInfoOrNull()!!.participants.map { it.amountMinor })
    }

    @Test fun `late older split revision is acknowledged without rolling receiver back`() = runBlocking {
        val (from, to, firstTransfer) = prepare()
        val senderTxn = from.first.txnDao().getAllSnapshot().single()
        from.second.editSplit(senderTxn, listOf(60, 40))
        val secondTransfer = from.first.sharingDao().outboxSnapshot()
            .map { splitJson.decodeFromString(SplitTransfer.serializer(), it.payloadJson) }
            .single { it.split.revision == 2 }

        assertTrue(to.second.receiveSplit(sender, secondTransfer).created)
        assertFalse(to.second.receiveSplit(sender, firstTransfer).created)

        val received = to.first.txnDao().getAllSnapshot().single()
        assertEquals(13_568L, received.amountMinor)
        assertEquals(2, received.splitInfoOrNull()!!.revision)
        assertEquals(2, to.first.sharingDao().receiptSnapshot().size)
    }

    @Test fun `receipt survives deletion and replay does not resurrect a transaction`() = runBlocking {
        val (_, to, transfer) = prepare()
        to.second.receiveSplit(sender, transfer)
        val received = to.first.txnDao().getAllSnapshot().single()
        to.first.txnDao().deleteById(received.id)
        assertFalse(to.second.receiveSplit(sender, transfer).created)
        assertTrue(to.first.txnDao().getAllSnapshot().isEmpty())
    }

    @Test fun `same operation id cannot split a manually entered expense twice`() = runBlocking {
        val (db, repo) = store(senderId, sender.name)
        repo.remember(receiver); repo.savePerson(receiverId, "")
        val operation = UUID.randomUUID().toString()
        val first = repo.queueSplit(transaction(), listOf(receiverId), operationId = operation)
        val second = repo.queueSplit(transaction(), listOf(receiverId), operationId = operation)
        assertEquals(first, second)
        assertEquals(1, db.txnDao().getAllSnapshot().size)
        assertEquals(1, db.sharingDao().outboxSnapshot().size)
    }

    @Test fun `outbox write failure rolls back sender share and metadata`() = runBlocking {
        val (db, repo) = store(senderId, sender.name)
        repo.remember(receiver); repo.savePerson(receiverId, "")
        val id = db.txnDao().upsert(transaction())
        db.openHelper.writableDatabase.execSQL("CREATE TRIGGER reject_outbox BEFORE INSERT ON split_outbox BEGIN SELECT RAISE(ABORT, 'simulated disk write failure'); END")
        assertTrue(runCatching { repo.queueSplit(transaction().copy(id = id), listOf(receiverId)) }.isFailure)
        val unchanged = db.txnDao().getById(id)!!
        assertEquals(33_920L, unchanged.amountMinor)
        assertNull(unchanged.splitGroupId)
        assertTrue(db.sharingDao().outboxSnapshot().isEmpty())
    }


    @Test fun `unknown sender requires approval and conflicting replay is rejected`() = runBlocking {
        val (_, to, transfer) = prepare()
        to.second.forgetPerson(senderId)
        assertFalse(to.second.receiveSplit(sender, transfer).accepted)
        assertTrue(to.first.txnDao().getAllSnapshot().isEmpty())
        to.second.savePerson(senderId, "")
        assertTrue(to.second.receiveSplit(sender, transfer).accepted)
        assertTrue(runCatching { to.second.receiveSplit(sender, transfer.copy(merchant = "Different payload")) }.isFailure)
        assertEquals("Dinner", to.first.txnDao().getAllSnapshot().single().merchant)
    }

    @Test fun `repository recreation retains queue and receiver attributes original sender`() = runBlocking {
        val (from, to, transfer) = prepare()
        val profiles = mock<ProfileStore>()
        whenever(profiles.snapshot()).thenReturn(LocalProfile(senderId, sender.name, null, true))
        whenever(profiles.ensureDeviceId()).thenReturn(senderId)
        val scheduler = mock<AutoBackupScheduler>()
        val gate = BackupStateGate(context)
        val restarted = SharingRepository(from.first, profiles, scheduler, PeopleRepository(from.first.peopleDao(), profiles, scheduler, gate), gate)
        assertEquals(transfer.transferId, restarted.dueFor(receiverId).single().transferId)
        to.second.receiveSplit(sender, transfer)
        val txn = to.first.txnDao().getAllSnapshot().single()
        assertEquals(sender.name, txn.sourceApp)
        assertEquals(senderId, txn.splitInfoOrNull()!!.senderDeviceId)
        assertEquals(transfer.sourceMessageBody, txn.sourceMessageBody)
        assertNull(txn.note)
    }

    @Test fun `maximum Long allocation is safe on Android 10`() {
        val shares = equalSplitAmounts(Long.MAX_VALUE, 3)
        assertEquals(Long.MAX_VALUE, shares.sum())
        assertTrue(shares.max() - shares.min() <= 1)
        assertEquals(listOf(50L, 50L), allocateWeightedAmounts(100, listOf(Int.MAX_VALUE, Int.MAX_VALUE)))
    }
    @Test fun `failed delivery stays paused until user retry without changing payload`() = runBlocking {
        val (from, _, transfer) = prepare()
        val before = from.first.sharingDao().outboxSnapshot().single()
        from.second.markFailed(transfer.transferId)
        assertTrue(from.second.dueFor(receiverId).isEmpty())
        val failed = from.first.sharingDao().outboxSnapshot().single()
        assertEquals(before.payloadJson, failed.payloadJson)
        assertEquals(1, failed.attempts)
        assertNotNull(failed.lastError)
        from.second.retryPending()
        val retried = from.second.dueFor(receiverId).single()
        assertEquals(before.payloadJson, retried.payloadJson)
        assertEquals(1, retried.attempts)
        assertNull(retried.lastError)
    }

    @Test fun `failed share does not block a new share to the same person`() = runBlocking {
        val (from, _, transfer) = prepare()
        from.second.markFailed(transfer.transferId)
        from.second.queueSplit(Txn(amountMinor = 50_000, direction = Direction.DEBIT,
            merchant = "New share", category = Category.OTHER, occurredAt = Instant.EPOCH), listOf(receiverId))
        val due = from.second.dueFor(receiverId)
        assertEquals(1, due.size)
        assertNotEquals(transfer.transferId, due.single().transferId)
        assertNotNull(from.first.sharingDao().pending(transfer.transferId)?.lastError)
    }

    @Test fun `edit replaces membership and preserves clearing delivery without sending later edits`() = runBlocking {
        val (from, to, first) = prepare()
        to.second.receiveSplit(sender, first)
        val newcomerId = "00000000-0000-0000-0000-000000000003"
        val newcomer = NearbyProfile(newcomerId, "Meera", publicKey = testPublicKey(3))
        val newStore = store(newcomerId, "Meera")
        newStore.second.remember(sender); newStore.second.savePerson(senderId, "Friend")
        from.second.remember(newcomer); from.second.savePerson(newcomerId, "Private nickname")
        val txn = from.first.txnDao().getAllSnapshot().single()
        from.second.editSplit(txn, listOf(60, 0, 40), includedParticipantIds = setOf(senderId, newcomerId),
            participantIds = listOf(senderId, receiverId, newcomerId))
        val second = from.first.sharingDao().outboxSnapshot().map { splitJson.decodeFromString(SplitTransfer.serializer(), it.payloadJson) }
        val clear = second.single { it.recipientDeviceId == receiverId }
        val added = second.single { it.recipientDeviceId == newcomerId }
        assertFalse(clear.split.participants.single { it.deviceId == receiverId }.included)
        assertTrue(newStore.second.receiveSplit(sender, added).created)
        to.second.receiveSplit(sender, clear)
        assertEquals(0L, to.first.txnDao().getAllSnapshot().single().amountMinor)
        assertEquals(13_568L, newStore.first.txnDao().getAllSnapshot().single().amountMinor)
        val latest = from.first.txnDao().getAllSnapshot().single()
        from.second.editSplit(latest, listOf(50, 50, 0), includedParticipantIds = setOf(senderId, newcomerId),
            participantIds = latest.splitInfoOrNull()!!.participants.map { it.deviceId })
        val pending = from.first.sharingDao().outboxSnapshot().map { splitJson.decodeFromString(SplitTransfer.serializer(), it.payloadJson) }
        assertEquals(clear, pending.single { it.recipientDeviceId == receiverId })
        val third = pending.single { it.recipientDeviceId == newcomerId }
        assertEquals(listOf(senderId, newcomerId), third.split.participants.map { it.deviceId })
        newStore.second.receiveSplit(sender, third)
        assertEquals(16_960L, newStore.first.txnDao().getAllSnapshot().single().amountMinor)
        assertEquals(2, third.split.editHistory.size)
        assertFalse(newStore.second.receiveSplit(sender, added).created)
        assertEquals(16_960L, newStore.first.txnDao().getAllSnapshot().single().amountMinor)
    }

    @Test fun `replacing all seven peers fits one clearing revision and does not accumulate tombstones`() = runBlocking {
        val (db, repo) = store(senderId, sender.name)
        val old = (10..16).map { "00000000-0000-0000-0000-${it.toString().padStart(12, '0')}" }
        val fresh = (20..26).map { "00000000-0000-0000-0000-${it.toString().padStart(12, '0')}" }
        (old + fresh).forEachIndexed { index, id -> repo.remember(NearbyProfile(id, "Peer $index", publicKey = testPublicKey(index + 10))); repo.savePerson(id, "") }
        repo.queueSplit(transaction(), old)
        val ids = listOf(senderId) + old + fresh
        repo.editSplit(db.txnDao().getAllSnapshot().single(), listOf(30) + List(7) { 0 } + List(7) { 10 },
            includedParticipantIds = (listOf(senderId) + fresh).toSet(), participantIds = ids)
        val revised = db.txnDao().getAllSnapshot().single().splitInfoOrNull()!!
        assertEquals(15, revised.participants.size)
        assertEquals(8, revised.participants.count { it.included })
        val nextIds = revised.participants.map { it.deviceId }
        repo.editSplit(db.txnDao().getAllSnapshot().single(), listOf(65) + List(7) { 5 } + List(7) { 0 },
            includedParticipantIds = (listOf(senderId) + fresh).toSet(), participantIds = nextIds)
        assertEquals(8, db.txnDao().getAllSnapshot().single().splitInfoOrNull()!!.participants.size)
    }

    @Test fun `initial zero shares and sub-paise rounding do not send empty expenses`() = runBlocking {
        val (db, repo) = store(senderId, sender.name)
        repo.remember(receiver);repo.savePerson(receiverId, "")
        for ((total, weights) in listOf(33920L to listOf(100, 0), 1L to listOf(50, 50))) {
            repo.queueSplit(transaction().copy(amountMinor = total), listOf(receiverId), weights)
            val txn = db.txnDao().getAllSnapshot().first { it.originalAmountMinor == total }
            val split = txn.splitInfoOrNull()!!
            assertEquals(total, txn.amountMinor)
            assertFalse(split.participants.last().included)
            assertEquals(listOf(100, 0), split.allocationPercents)
            assertTrue(db.sharingDao().outboxSnapshot().isEmpty())
        }
    }

    @Test fun `legacy zero recipient does not receive subsequent metadata edits`() = runBlocking {
        val (from, _, transfer) = prepare()
        val original = from.first.txnDao().getAllSnapshot().single()
        val zero = transfer.split.copy(participants = transfer.split.participants.map {
            it.copy(amountMinor = if (it.deviceId == senderId) transfer.split.originalAmountMinor else 0)
        }, allocationPercents = listOf(100, 0))
        from.second.refreshPendingSplitMetadata(original.copy(
            merchant = "Private later title", splitInfoJson = splitJson.encodeToString(SplitInfo.serializer(), zero),
        ))
        assertEquals(transfer, splitJson.decodeFromString(SplitTransfer.serializer(), from.first.sharingDao().outboxSnapshot().single().payloadJson))
    }

    @Test fun `legacy included zero delivery acknowledges without creating an expense`() = runBlocking {
        val (from, to, first) = prepare()
        val zero = first.copy(split = first.split.copy(participants = first.split.participants.map {
            it.copy(amountMinor = if (it.deviceId == senderId) first.split.originalAmountMinor else 0)
        }, allocationPercents = listOf(100, 0)))
        assertTrue(to.second.receiveSplit(sender, zero).accepted)
        assertTrue(to.first.txnDao().getAllSnapshot().isEmpty())
        assertNotNull(to.first.sharingDao().receipt(zero.transferId)!!.revisionJson)
        from.second.editSplit(from.first.txnDao().getAllSnapshot().single(), listOf(60, 40))
        val update = splitJson.decodeFromString(SplitTransfer.serializer(), from.first.sharingDao().outboxSnapshot().single().payloadJson)
        assertTrue(to.second.receiveSplit(sender, update).created)
        assertEquals(13_568L, to.first.txnDao().getAllSnapshot().single().amountMinor)
    }

}
