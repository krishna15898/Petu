package com.example.petu.feature.finance.domain.repository

import com.example.petu.feature.finance.data.db.CategoryTotal
import com.example.petu.feature.finance.data.model.Account
import com.example.petu.feature.finance.data.model.CategoryRule
import com.example.petu.feature.finance.data.model.Direction
import com.example.petu.feature.finance.data.model.RawMessageRecord
import com.example.petu.feature.finance.data.model.RawMessageStatus
import com.example.petu.feature.finance.data.model.Txn
import kotlinx.coroutines.flow.Flow
import java.time.Instant

interface FinanceRepository {
    fun getActiveAccounts(): Flow<List<Account>>
    suspend fun upsertAccount(account: Account): Long
    suspend fun archiveAccount(id: Long)
    suspend fun findAccountByTail(tail: String): Account?

    fun getAllTxns(): Flow<List<Txn>>
    fun getTxnsForRange(start: Instant, end: Instant): Flow<List<Txn>>
    fun getCategoryTotalsForRange(start: Instant, end: Instant): Flow<List<CategoryTotal>>
    suspend fun getTxnById(id: Long): Txn?
    suspend fun upsertTxn(txn: Txn): Long
    suspend fun deleteTxn(id: Long)

    /** An existing txn matching amount+direction (+account, when known) within [start, end] - cross-source dedupe (ADR-005). */
    suspend fun findNearbyTxn(direction: Direction, amountMinor: Long, accountId: Long?, start: Instant, end: Instant): Txn?

    /** Merchant -> category dictionary. */
    suspend fun getCategoryRule(merchantNormalized: String): CategoryRule?
    suspend fun upsertCategoryRule(rule: CategoryRule)
    fun getAllCategoryRules(): Flow<List<CategoryRule>>

    /** Returns null if [record.contentHash] already exists (dedup on rescans), else the new row's id. */
    suspend fun insertRawMessageIfNew(record: RawMessageRecord): Long?
    suspend fun updateRawMessageResult(id: Long, status: RawMessageStatus, resultingTxnId: Long?)
    fun getPendingReviewMessages(): Flow<List<RawMessageRecord>>

    /** Unfiltered snapshots - used by backup export. */
    suspend fun getAllAccountsSnapshot(): List<Account>
    suspend fun getAllTxnsSnapshot(): List<Txn>
    suspend fun getAllRawMessagesSnapshot(): List<RawMessageRecord>
    suspend fun getAllCategoryRulesSnapshot(): List<CategoryRule>

    /** Used by backup import to restore a full snapshot. */
    suspend fun replaceAllAccounts(accounts: List<Account>)
    suspend fun replaceAllTxns(txns: List<Txn>)
    suspend fun replaceAllRawMessages(records: List<RawMessageRecord>)
    suspend fun replaceAllCategoryRules(rules: List<CategoryRule>)
}
