package com.mrperfectlyfine.petu.feature.finance.data.repository

import com.mrperfectlyfine.petu.core.backup.AutoBackupScheduler
import com.mrperfectlyfine.petu.core.backup.BackupStateGate
import com.mrperfectlyfine.petu.feature.finance.data.db.AccountDao
import com.mrperfectlyfine.petu.feature.finance.data.db.CategoryRuleDao
import com.mrperfectlyfine.petu.feature.finance.data.db.CategoryTotal
import com.mrperfectlyfine.petu.feature.finance.data.db.RawMessageDao
import com.mrperfectlyfine.petu.feature.finance.data.db.TxnDao
import com.mrperfectlyfine.petu.feature.finance.data.model.Account
import com.mrperfectlyfine.petu.feature.finance.data.model.CategoryRule
import com.mrperfectlyfine.petu.feature.finance.data.model.Direction
import com.mrperfectlyfine.petu.feature.finance.data.model.RawMessageRecord
import com.mrperfectlyfine.petu.feature.finance.data.model.RawMessageStatus
import com.mrperfectlyfine.petu.feature.finance.data.model.Txn
import com.mrperfectlyfine.petu.feature.finance.domain.repository.FinanceRepository
import kotlinx.coroutines.flow.Flow
import java.time.Instant
import javax.inject.Inject

class RoomFinanceRepositoryImpl @Inject constructor(
    private val accountDao: AccountDao,
    private val txnDao: TxnDao,
    private val rawMessageDao: RawMessageDao,
    private val categoryRuleDao: CategoryRuleDao,
    private val autoBackupScheduler: AutoBackupScheduler,
    private val backupGate: BackupStateGate,
) : FinanceRepository {

    override fun getActiveAccounts(): Flow<List<Account>> = accountDao.getActive()
    override fun getAllAccounts(): Flow<List<Account>> = accountDao.observeAll()
    override suspend fun upsertAccount(account: Account): Long = backupGate.withStableState {
        accountDao.upsert(account).also { autoBackupScheduler.requestBackup() }
    }

    override suspend fun archiveAccount(id: Long) = backupGate.withStableState {
        accountDao.archive(id)
        autoBackupScheduler.requestBackup()
    }
    override suspend fun findAccountByTail(tail: String): Account? = backupGate.withStableState { accountDao.findByTail(tail) }

    override fun getAllTxns(): Flow<List<Txn>> = txnDao.getAll()
    override fun getTxnsForRange(start: Instant, end: Instant): Flow<List<Txn>> = txnDao.getForRange(start, end)
    override fun getCategoryTotalsForRange(start: Instant, end: Instant): Flow<List<CategoryTotal>> =
        txnDao.getCategoryTotalsForRange(start, end)
    override suspend fun getTxnById(id: Long): Txn? = backupGate.withStableState { txnDao.getById(id) }
    override suspend fun upsertTxn(txn: Txn): Long = backupGate.withStableState {
        txnDao.upsert(txn).also { autoBackupScheduler.requestBackup() }
    }

    override suspend fun deleteTxn(id: Long) = backupGate.withStableState {
        txnDao.deleteById(id)
        autoBackupScheduler.requestBackup()
    }

    override suspend fun findNearbyTxn(
        direction: Direction,
        amountMinor: Long,
        accountId: Long?,
        merchantNormalized: String,
        start: Instant,
        end: Instant,
    ): Txn? = backupGate.withStableState { txnDao.findNearby(direction, amountMinor, accountId, merchantNormalized, start, end) }

    override suspend fun getCategoryRule(merchantNormalized: String): CategoryRule? =
        backupGate.withStableState { categoryRuleDao.get(merchantNormalized) }
    override suspend fun upsertCategoryRule(rule: CategoryRule) = backupGate.withStableState {
        categoryRuleDao.upsert(rule)
        autoBackupScheduler.requestBackup()
    }
    override fun getAllCategoryRules(): Flow<List<CategoryRule>> = categoryRuleDao.getAll()

    override suspend fun insertRawMessageIfNew(record: RawMessageRecord): Long? = backupGate.withStableState {
        val id = rawMessageDao.insert(record).takeIf { it != -1L }
        if (id != null) autoBackupScheduler.requestBackup()
        id
    }
    override suspend fun getRawMessageByHash(contentHash: String): RawMessageRecord? =
        backupGate.withStableState { rawMessageDao.getByHash(contentHash) }
    override suspend fun getRawMessageById(id: Long): RawMessageRecord? = backupGate.withStableState { rawMessageDao.getById(id) }
    override fun getAllRawMessages(): Flow<List<RawMessageRecord>> = rawMessageDao.observeAll()
    override suspend fun updateRawMessageResult(id: Long, status: RawMessageStatus, resultingTxnId: Long?) = backupGate.withStableState {
        rawMessageDao.updateResult(id, status, resultingTxnId)
        autoBackupScheduler.requestBackup()
    }

    override suspend fun getAllAccountsSnapshot(): List<Account> = backupGate.withStableState { accountDao.getAllSnapshot() }
    override suspend fun getAllTxnsSnapshot(): List<Txn> = backupGate.withStableState { txnDao.getAllSnapshot() }
    override suspend fun getPendingAiTxnsSnapshot(): List<Txn> = backupGate.withStableState { txnDao.getPendingAiSnapshot() }
    override suspend fun getAllRawMessagesSnapshot(): List<RawMessageRecord> = backupGate.withStableState { rawMessageDao.getAllSnapshot() }
    override suspend fun getAllCategoryRulesSnapshot(): List<CategoryRule> = backupGate.withStableState { categoryRuleDao.getAllSnapshot() }

    override suspend fun replaceAllAccounts(accounts: List<Account>) = backupGate.withStableState {
        accountDao.replaceAll(accounts)
        autoBackupScheduler.requestBackup()
    }

    override suspend fun replaceAllTxns(txns: List<Txn>) = backupGate.withStableState {
        txnDao.replaceAll(txns)
        autoBackupScheduler.requestBackup()
    }

    override suspend fun replaceAllRawMessages(records: List<RawMessageRecord>) = backupGate.withStableState {
        rawMessageDao.replaceAll(records)
        autoBackupScheduler.requestBackup()
    }

    override suspend fun replaceAllCategoryRules(rules: List<CategoryRule>) = backupGate.withStableState {
        categoryRuleDao.replaceAll(rules)
        autoBackupScheduler.requestBackup()
    }
}
