package com.mrperfectlyfine.petu.feature.finance.domain.repository

import com.mrperfectlyfine.petu.feature.finance.data.db.CategoryTotal
import com.mrperfectlyfine.petu.feature.finance.data.model.Account
import com.mrperfectlyfine.petu.feature.finance.data.model.CategoryRule
import com.mrperfectlyfine.petu.feature.finance.data.model.Direction
import com.mrperfectlyfine.petu.feature.finance.data.model.RawMessageRecord
import com.mrperfectlyfine.petu.feature.finance.data.model.RawMessageStatus
import com.mrperfectlyfine.petu.feature.finance.data.model.Txn
import kotlinx.coroutines.flow.Flow
import java.time.Instant

interface FinanceRepository {
    fun getActiveAccounts(): Flow<List<Account>>
    fun getAllAccounts(): Flow<List<Account>>
    suspend fun upsertAccount(account: Account): Long
    suspend fun archiveAccount(id: Long)
    suspend fun findAccountByTail(tail: String): Account?

    fun getAllTxns(): Flow<List<Txn>>
    fun getTxnsForRange(start: Instant, end: Instant): Flow<List<Txn>>
    fun getCategoryTotalsForRange(start: Instant, end: Instant): Flow<List<CategoryTotal>>
    suspend fun getTxnById(id: Long): Txn?
    suspend fun upsertTxn(txn: Txn): Long
    suspend fun deleteTxn(id: Long)

    /**
     * Cross-source dedupe candidate. If the account is unknown, merchant identity
     * must also match so two same-value purchases close together are not collapsed.
     */
    suspend fun findNearbyTxn(
        direction: Direction,
        amountMinor: Long,
        accountId: Long?,
        merchantNormalized: String,
        start: Instant,
        end: Instant,
    ): Txn?

    suspend fun getCategoryRule(merchantNormalized: String): CategoryRule?
    suspend fun upsertCategoryRule(rule: CategoryRule)
    fun getAllCategoryRules(): Flow<List<CategoryRule>>

    suspend fun insertRawMessageIfNew(record: RawMessageRecord): Long?
    suspend fun getRawMessageByHash(contentHash: String): RawMessageRecord?
    suspend fun getRawMessageById(id: Long): RawMessageRecord?
    fun getAllRawMessages(): Flow<List<RawMessageRecord>>
    suspend fun updateRawMessageResult(id: Long, status: RawMessageStatus, resultingTxnId: Long?)

    suspend fun getAllAccountsSnapshot(): List<Account>
    suspend fun getAllTxnsSnapshot(): List<Txn>
    suspend fun getPendingAiTxnsSnapshot(): List<Txn>
    suspend fun getAllRawMessagesSnapshot(): List<RawMessageRecord>
    suspend fun getAllCategoryRulesSnapshot(): List<CategoryRule>

    suspend fun replaceAllAccounts(accounts: List<Account>)
    suspend fun replaceAllTxns(txns: List<Txn>)
    suspend fun replaceAllRawMessages(records: List<RawMessageRecord>)
    suspend fun replaceAllCategoryRules(rules: List<CategoryRule>)
}
