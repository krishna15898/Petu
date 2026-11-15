package com.mrperfectlyfine.petu.feature.finance.data.db

import android.content.Context
import androidx.room.Room
import com.mrperfectlyfine.petu.feature.finance.data.model.Category
import com.mrperfectlyfine.petu.feature.finance.data.model.Direction
import com.mrperfectlyfine.petu.feature.finance.data.model.RawMessageRecord
import com.mrperfectlyfine.petu.feature.finance.data.model.RawMessageStatus
import com.mrperfectlyfine.petu.feature.finance.data.model.Txn
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.json.Json
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.time.Instant

/** Exercises the production Room projections, including ledger-only invalidation. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29], manifest = Config.NONE)
class RawMessageDeletionTest {
    private lateinit var db: FinanceDatabase
    private val context: Context get() = RuntimeEnvironment.getApplication()
    private val postedAt = Instant.parse("2026-10-09T08:00:00Z")

    @Before fun open() {
        db = Room.inMemoryDatabaseBuilder(context, FinanceDatabase::class.java)
            .allowMainThreadQueries()
            .build()
    }

    @After fun close() {
        db.close()
    }

    private fun capture(id: Long, txnId: Long? = 41) = RawMessageRecord(
        id = id,
        sourceId = "synthetic.bank.$id",
        sender = "QA-BANK-$id",
        sourceLabel = "Synthetic bank $id",
        body = "Synthetic notification $id: INR 150.00 debited at QA merchant.",
        postedAt = postedAt.plusSeconds(id),
        contentHash = "synthetic-capture-hash-$id",
        resultingTxnId = txnId,
        status = RawMessageStatus.AUTO_MATCHED,
    )

    private suspend fun insertTransaction(id: Long = 41) {
        db.txnDao().upsert(
            Txn(
                id = id,
                amountMinor = 15_000,
                direction = Direction.DEBIT,
                merchant = "QA merchant",
                category = Category.OTHER,
                occurredAt = postedAt,
            ),
        )
    }

    private suspend fun assertProjectedReads(expected: RawMessageRecord) {
        val dao = db.rawMessageDao()
        assertEquals(expected, dao.getById(expected.id))
        assertEquals(expected, dao.getByHash(expected.contentHash))
        assertEquals(expected, dao.observeAll().first().single { it.id == expected.id })
    }

    @Test fun `missing linked transaction projects Deleted while snapshot retains audit history`() = runBlocking {
        val record = capture(1)
        db.rawMessageDao().insert(record)

        assertProjectedReads(record.copy(status = RawMessageStatus.DELETED))
        assertEquals(listOf(record), db.rawMessageDao().getAllSnapshot())

        // Reading projects the status; the original audit result remains a tombstone.
        db.openHelper.readableDatabase.query(
            "SELECT status, resultingTxnId FROM raw_message_records WHERE id = 1",
        ).use { cursor ->
            cursor.moveToFirst()
            assertEquals("AUTO_MATCHED", cursor.getString(0))
            assertEquals(41L, cursor.getLong(1))
        }
    }

    @Test fun `existing linked transaction retains Auto matched from every read path`() = runBlocking {
        insertTransaction()
        val record = capture(1)
        db.rawMessageDao().insert(record)

        assertProjectedReads(record)
        assertEquals(listOf(record), db.rawMessageDao().getAllSnapshot())
    }

    @Test fun `unlinked capture retains its original status from every read path`() = runBlocking {
        val record = capture(1, txnId = null).copy(status = RawMessageStatus.IGNORED_NOT_TRANSACTION)
        db.rawMessageDao().insert(record)

        assertProjectedReads(record)
        assertEquals(listOf(record), db.rawMessageDao().getAllSnapshot())
    }

    @Test fun `legacy audit snapshot survives serialized restore and projects Deleted`() = runBlocking {
        val record = capture(1)
        db.rawMessageDao().insert(record)
        val snapshot = db.rawMessageDao().getAllSnapshot().single()
        assertEquals(record, snapshot)
        val encoded = Json.encodeToString(RawMessageRecord.serializer(), snapshot)
        val restored = Json.decodeFromString(RawMessageRecord.serializer(), encoded)
        assertEquals(record, restored)

        db.rawMessageDao().replaceAll(listOf(restored))

        assertProjectedReads(record.copy(status = RawMessageStatus.DELETED))
        assertEquals(listOf(record), db.rawMessageDao().getAllSnapshot())
    }

    @Test fun `deleting ledger row updates every linked capture without erasing audit details`() = runBlocking {
        insertTransaction()
        val records = listOf(capture(1), capture(2))
        db.rawMessageDao().insertAll(records)
        val emissions = Channel<List<RawMessageRecord>>(Channel.UNLIMITED)
        val observer = launch {
            db.rawMessageDao().observeAll().collect { emissions.send(it) }
        }
        try {
            val initial = withTimeout(5_000) { emissions.receive() }
            assertEquals(records.associateBy { it.id }, initial.associateBy { it.id })

            // Only txns changes: Room must still invalidate the captured-message Flow.
            db.txnDao().deleteById(41)

            val expected = records.map { it.copy(status = RawMessageStatus.DELETED) }
            val deleted = withTimeout(5_000) {
                var emission = emissions.receive()
                while (emission.any { it.status != RawMessageStatus.DELETED }) {
                    emission = emissions.receive()
                }
                emission
            }
            assertEquals(expected.associateBy { it.id }, deleted.associateBy { it.id })
            expected.forEach { assertProjectedReads(it) }
            assertEquals(records.associateBy { it.id }, db.rawMessageDao().getAllSnapshot().associateBy { it.id })
        } finally {
            observer.cancelAndJoin()
            emissions.close()
        }
    }
}
