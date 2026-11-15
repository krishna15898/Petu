package com.mrperfectlyfine.petu.feature.finance.domain.rules

import androidx.room.Room
import com.mrperfectlyfine.petu.core.backup.BackupStateGate
import com.mrperfectlyfine.petu.feature.finance.data.db.FinanceDatabase
import com.mrperfectlyfine.petu.feature.finance.data.model.*
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.kotlin.mock
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.time.Instant

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29], manifest = Config.NONE)
class RuleMessageRepositoryTest {
    private lateinit var db: FinanceDatabase
    private lateinit var gate: BackupStateGate
    private lateinit var repository: RuleMessageRepository
    private val date = Instant.parse("2026-11-14T08:00:00Z")
    private val body = "Sent Rs.55.00 to CORNER SHOP. Ref 12345678"

    @Before fun open() {
        val context = RuntimeEnvironment.getApplication()
        db = Room.inMemoryDatabaseBuilder(context, FinanceDatabase::class.java).allowMainThreadQueries().build()
        gate = BackupStateGate(context)
        repository = RuleMessageRepository(db, gate)
    }
    @After fun close() = db.close()

    private fun capture(id: Long, at: Instant = date, text: String = body, txn: Long? = null) = RawMessageRecord(
        id, "notification", "synthetic.messages", "Messages", text, at, "capture-$id", txn,
        RawMessageStatus.IGNORED_NOT_TRANSACTION,
    )
    private fun txn(id: Long, at: Instant = date) = Txn(id = id, amountMinor = 5500, direction = Direction.DEBIT,
        merchant = "Water bottle", category = Category.GROCERIES, occurredAt = at,
        originalOccurredAtEpochMs = at.toEpochMilli(), source = TxnSource.NOTIFICATION,
        sourceId = "notification", sourceSender = "synthetic.messages", sourceMessageBody = body)

    @Test fun pagesUseStableCursorsAndSearchAllHistoryBeyondTheLoadedPreview() = runBlocking {
        db.rawMessageDao().insertAll((1L..65).map { capture(it) })
        val generation = gate.captureCommandGeneration()
        val first = repository.page("", null, generation)
        assertEquals((65L downTo 36).toList(), first.map { it.rowId })
        db.rawMessageDao().insert(capture(1000, date.plusSeconds(1))) // A new head cannot shift the old cursor.
        val second = repository.page("", first.last(), generation)
        val third = repository.page("", second.last(), generation)
        assertEquals((65L downTo 1).toList(), (first + second + third).map { it.rowId })
        val old = date.minusSeconds(90L * 86400)
        db.txnDao().upsert(txn(99, old).copy(sourceMessageBody = "x".repeat(500) + " Old BONUS credited Rs.80.00"))
        val result = repository.page("bonus", null, generation).single()
        assertEquals(1, result.sourceKind)
        assertEquals(old.toEpochMilli(), result.postedAtEpochMs)
        assertEquals(360, result.preview.length)
        assertFalse(result.preview.contains("BONUS"))
        assertTrue(result.bodyLength > result.preview.length)
    }

    @Test fun liveCaptureAndArchivedOriginalAppearOnceAndSelectionOnlyCreatesADraft() = runBlocking {
        val txn = txn(7)
        db.txnDao().upsert(txn)
        val capture = capture(9, txn = txn.id)
        db.rawMessageDao().insert(capture)
        val generation = gate.captureCommandGeneration()
        val source = repository.page("", null, generation).single()
        assertEquals(0, source.sourceKind)
        val draft = repository.draft(source, generation)
        assertEquals("Water bottle messages", draft.name)
        assertEquals(body, draft.exampleMessage)
        assertEquals("Groceries", AnalysisRules.directive(draft.prompt, "Category"))
        assertEquals(listOf(txn), db.txnDao().getAllSnapshot())
        assertEquals(listOf(capture), db.rawMessageDao().getAllSnapshot())
        assertTrue(db.analysisRuleDao().snapshot().isEmpty())
        db.rawMessageDao().deleteBefore(date.plusSeconds(1))
        val archived = repository.page("", null, generation).single()
        assertEquals(1, archived.sourceKind)
        assertEquals(draft.exampleMessage, repository.draft(archived, generation).exampleMessage)
        // Existing rule persistence already carries the original message and generated format.
        val saved = AnalysisRuleRepository(db, mock(), gate).save(draft)
        assertEquals(saved, db.analysisRuleDao().get(saved.id))
        assertEquals(AnalysisRules.fingerprint(body), saved.matchText)
    }

    @Test fun deletedSpendDoesNotPreventUsingItsRetainedMessageOrRecreateTheSpend() = runBlocking {
        db.rawMessageDao().insert(capture(1, txn = 999))
        val generation = gate.captureCommandGeneration()
        val source = repository.page("", null, generation).single()
        val draft = repository.draft(source, generation)
        assertEquals(body, draft.exampleMessage)
        AnalysisRules.validate(draft)
        assertTrue(db.txnDao().getAllSnapshot().isEmpty())
        db.rawMessageDao().deleteAll()
        try {
            repository.draft(source, generation)
            fail("Missing messages must not turn into an empty or stale rule")
        } catch (expected: IllegalArgumentException) {
            assertTrue(expected.message.orEmpty().contains("no longer available"))
        }
    }
}
