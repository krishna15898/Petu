package com.example.petu.feature.finance.data.repository

import com.example.petu.core.backup.AutoBackupScheduler
import com.example.petu.feature.finance.data.db.AccountDao
import com.example.petu.feature.finance.data.db.CategoryRuleDao
import com.example.petu.feature.finance.data.db.CategoryTotal
import com.example.petu.feature.finance.data.db.RawMessageDao
import com.example.petu.feature.finance.data.db.TxnDao
import com.example.petu.feature.finance.data.model.Account
import com.example.petu.feature.finance.data.model.CategoryRule
import com.example.petu.feature.finance.data.model.Direction
import com.example.petu.feature.finance.data.model.RawMessageRecord
import com.example.petu.feature.finance.data.model.RawMessageStatus
import com.example.petu.feature.finance.data.model.Txn
import com.example.petu.feature.finance.domain.repository.FinanceRepository
import kotlinx.coroutines.flow.Flow
import java.time.Instant
import javax.inject.Inject

class RoomFinanceRepositoryImpl @Inject constructor(
    private val accountDao: AccountDao,
    private val txnDao: TxnDao,
    private val rawMessageDao: RawMessageDao,
    private val categoryRuleDao: CategoryRuleDao,
    private val autoBackupScheduler: AutoBackupScheduler,
) : FinanceRepository {

    override fun getActiveAccounts(): Flow<List<Account>> = accountDao.getActive()
    override fun getAllAccounts(): Flow<List<Account>> = accountDao.observeAll()
    override suspend fun upsertAccount(account: Account): Long =
        accountDao.upsert(account).also { autoBackupScheduler.requestBackup() }

    override suspend fun archiveAccount(id: Long) {
        accountDao.archive(id)
        autoBackupScheduler.requestBackup()
    }
    override suspend fun findAccountByTail(tail: String): Account? = accountDao.findByTail(tail)

    override fun getAllTxns(): Flow<List<Txn>> = txnDao.getAll()
    override fun getTxnsForRange(start: Instant, end: Instant): Flow<List<Txn>> = txnDao.getForRange(start, end)
    override fun getCategoryTotalsForRange(start: Instant, end: Instant): Flow<List<CategoryTotal>> =
        txnDao.getCategoryTotalsForRange(start, end)
    override suspend fun getTxnById(id: Long): Txn? = txnDao.getById(id)
    override suspend fun upsertTxn(txn: Txn): Long =
        txnDao.upsert(txn).also { autoBackupScheduler.requestBackup() }

    override suspend fun deleteTxn(id: Long) {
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
    ): Txn? = txnDao.findNearby(direction, amountMinor, accountId, merchantNormalized, start, end)

    override suspend fun getCategoryRule(merchantNormalized: String): CategoryRule? =
        categoryRuleDao.get(merchantNormalized)
    override suspend fun upsertCategoryRule(rule: CategoryRule) {
        categoryRuleDao.upsert(rule)
        autoBackupScheduler.requestBackup()
    }
    override fun getAllCategoryRules(): Flow<List<CategoryRule>> = categoryRuleDao.getAll()

    override suspend fun insertRawMessageIfNew(record: RawMessageRecord): Long? {
        val id = rawMessageDao.insert(record).takeIf { it != -1L }
        if (id != null) autoBackupScheduler.requestBackup()
        return id
    }
    override suspend fun getRawMessageByHash(contentHash: String): RawMessageRecord? =
        rawMessageDao.getByHash(contentHash)
    override suspend fun getRawMessageById(id: Long): RawMessageRecord? = rawMessageDao.getById(id)
    override fun getAllRawMessages(): Flow<List<RawMessageRecord>> = rawMessageDao.observeAll()
    override suspend fun updateRawMessageResult(id: Long, status: RawMessageStatus, resultingTxnId: Long?) {
        rawMessageDao.updateResult(id, status, resultingTxnId)
        autoBackupScheduler.requestBackup()
    }

    override suspend fun getAllAccountsSnapshot(): List<Account> = accountDao.getAllSnapshot()
    override suspend fun getAllTxnsSnapshot(): List<Txn> = txnDao.getAllSnapshot()
    override suspend fun getPendingAiTxnsSnapshot(): List<Txn> = txnDao.getPendingAiSnapshot()
    override suspend fun getAllRawMessagesSnapshot(): List<RawMessageRecord> = rawMessageDao.getAllSnapshot()
    override suspend fun getAllCategoryRulesSnapshot(): List<CategoryRule> = categoryRuleDao.getAllSnapshot()

    override suspend fun replaceAllAccounts(accounts: List<Account>) {
        accountDao.replaceAll(accounts)
        autoBackupScheduler.requestBackup()
    }

    override suspend fun replaceAllTxns(txns: List<Txn>) {
        txnDao.replaceAll(txns)
        autoBackupScheduler.requestBackup()
    }

    override suspend fun replaceAllRawMessages(records: List<RawMessageRecord>) {
        rawMessageDao.replaceAll(records)
        autoBackupScheduler.requestBackup()
    }

    override suspend fun replaceAllCategoryRules(rules: List<CategoryRule>) {
        categoryRuleDao.replaceAll(rules)
        autoBackupScheduler.requestBackup()
    }
}
