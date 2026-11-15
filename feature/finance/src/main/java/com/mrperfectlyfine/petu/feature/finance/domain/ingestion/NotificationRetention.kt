package com.mrperfectlyfine.petu.feature.finance.domain.ingestion

import com.mrperfectlyfine.petu.core.backup.AutoBackupScheduler
import com.mrperfectlyfine.petu.core.backup.BackupStateGate
import com.mrperfectlyfine.petu.feature.finance.data.db.FinanceDatabase
import java.time.Duration
import java.time.Instant
import javax.inject.Inject
import javax.inject.Singleton

/** The capture audit is temporary; saved ledger rows and source snapshots are independent. */
@Singleton
class NotificationRetention @Inject constructor(
    private val db: FinanceDatabase,
    private val gate: BackupStateGate,
    private val backups: AutoBackupScheduler,
) {
    suspend fun prune(now: Instant = Instant.now()): Int = gate.withStableState {
        val removed = db.rawMessageDao().deleteBefore(cutoff(now))
        if (removed > 0) backups.requestBackup()
        removed
    }

    companion object {
        const val DAYS = 30L
        fun cutoff(now: Instant = Instant.now()): Instant = now.minus(Duration.ofDays(DAYS))
    }
}
