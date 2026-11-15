package com.mrperfectlyfine.petu.feature.finance.data.repository

import android.content.Context
import androidx.room.Room
import androidx.room.withTransaction
import com.mrperfectlyfine.petu.core.backup.AutoBackupScheduler
import com.mrperfectlyfine.petu.core.backup.BackupEngine
import com.mrperfectlyfine.petu.core.backup.BackupRecoveryRequiredException
import com.mrperfectlyfine.petu.core.backup.BackupStaleCommandException
import com.mrperfectlyfine.petu.core.backup.BackupStateGate
import com.mrperfectlyfine.petu.core.common.AppResult
import com.mrperfectlyfine.petu.core.miniapp.BackupContributor
import com.mrperfectlyfine.petu.core.miniapp.BackupReadContext
import com.mrperfectlyfine.petu.core.miniapp.BackupWriteContext
import com.mrperfectlyfine.petu.feature.finance.data.db.FinanceDatabase
import com.mrperfectlyfine.petu.feature.finance.data.model.Category
import com.mrperfectlyfine.petu.feature.finance.data.model.Direction
import com.mrperfectlyfine.petu.feature.finance.data.model.Txn
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.time.Instant
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.decodeFromJsonElement
import kotlinx.serialization.json.encodeToJsonElement
import org.junit.After
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.kotlin.clearInvocations
import org.mockito.kotlin.mock
import org.mockito.kotlin.never
import org.mockito.kotlin.verify
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29], manifest = Config.NONE)
class RoomFinanceRepositoryStateTest {
    private val context: Context = RuntimeEnvironment.getApplication()
    private val db = Room.inMemoryDatabaseBuilder(context, FinanceDatabase::class.java).allowMainThreadQueries().build()
    private val backups = mock<AutoBackupScheduler>()
    private val txn = Txn(id = 1, amountMinor = 100, direction = Direction.DEBIT,
        merchant = "Saved spend", category = Category.OTHER, occurredAt = Instant.EPOCH)
    private fun repository(gate: BackupStateGate) = RoomFinanceRepositoryImpl(
        db.accountDao(), db.txnDao(), db.rawMessageDao(), db.categoryRuleDao(), backups, gate,
    )
    @After fun close() { db.close(); context.getSharedPreferences("backup_restore_state", Context.MODE_PRIVATE).edit().clear().commit() }

    @Test fun queuedPreRestoreWriteCannotReplaceRestoredRowOrScheduleBackup() = runBlocking {
        val gate = BackupStateGate(context)
        val repo = repository(gate)
        repo.upsertTxn(txn)
        val contributor = object : BackupContributor {
            override val domain = "finance"
            override val version = 1
            override suspend fun export(ctx: BackupWriteContext): JsonElement = Json.encodeToJsonElement(repo.getAllTxnsSnapshot())
            override suspend fun import(payload: JsonElement, payloadVersion: Int, ctx: BackupReadContext) {
                repo.replaceAllTxns(Json.decodeFromJsonElement<List<Txn>>(payload))
            }
        }
        val engine = BackupEngine(context, gate)
        val archive = ByteArrayOutputStream()
        assertTrue(engine.export(archive, listOf(contributor), 1) is AppResult.Success)
        val captured = gate.captureCommandGeneration()
        repo.upsertTxn(txn.copy(merchant = "Before restore"))
        assertTrue(engine.import(ByteArrayInputStream(archive.toByteArray()), listOf(contributor)) is AppResult.Success)
        clearInvocations(backups)
        val error = runCatching {
            gate.withCommandGeneration(captured) { repo.upsertTxn(txn.copy(merchant = "Queued obsolete draft")) }
        }.exceptionOrNull()
        assertTrue(error is BackupStaleCommandException)
        assertEquals(txn, db.txnDao().getById(txn.id))
        verify(backups, never()).requestBackup()
    }

    @Test fun recoveryRequiredRejectsWriteBeforeDatabaseAndBackupRequest() = runBlocking {
        db.txnDao().upsert(txn)
        context.getSharedPreferences("backup_restore_state", Context.MODE_PRIVATE).edit()
            .putBoolean("recovery_required", true).commit()
        val repo = repository(BackupStateGate(context))
        assertTrue(runCatching { repo.deleteTxn(txn.id) }.exceptionOrNull() is BackupRecoveryRequiredException)
        assertEquals(txn, db.txnDao().getById(txn.id))
        verify(backups, never()).requestBackup()
    }

    @Test fun stableRepositoryReentryInsideRoomTransactionCompletes() = runBlocking {
        val gate = BackupStateGate(context)
        val repo = repository(gate)
        withTimeout(5_000) {
            gate.withStableState { db.withTransaction { repo.upsertTxn(txn) } }
        }
        assertEquals(txn, repo.getTxnById(txn.id))
    }

    @Test fun retentionDeletesOnlyExpiredCaptureRowsAndPreservesLedgerSourceSnapshot() = runBlocking {
        val now = Instant.parse("2026-11-02T12:00:00Z")
        val cutoff = com.mrperfectlyfine.petu.feature.finance.domain.ingestion.NotificationRetention.cutoff(now)
        val saved = txn.copy(sourceMessageBody = "Original payment message")
        db.txnDao().upsert(saved)
        val expired = com.mrperfectlyfine.petu.feature.finance.data.model.RawMessageRecord(
            id = 1, sourceId = "notification", sender = "synthetic.bank", body = "Original payment message",
            postedAt = cutoff.minusMillis(1), contentHash = "expired", resultingTxnId = saved.id,
            status = com.mrperfectlyfine.petu.feature.finance.data.model.RawMessageStatus.AUTO_MATCHED,
        )
        db.rawMessageDao().insert(expired)
        db.rawMessageDao().insert(expired.copy(id = 2, contentHash = "boundary", postedAt = cutoff))
        val retention = com.mrperfectlyfine.petu.feature.finance.domain.ingestion.NotificationRetention(db, BackupStateGate(context), backups)
        assertEquals(1, retention.prune(now))
        assertNull(db.rawMessageDao().getById(1))
        assertNotNull(db.rawMessageDao().getById(2))
        assertEquals(saved, db.txnDao().getById(saved.id))
        verify(backups).requestBackup()
        clearInvocations(backups)
        assertEquals(0, retention.prune(now))
        verify(backups, never()).requestBackup()
    }
}
