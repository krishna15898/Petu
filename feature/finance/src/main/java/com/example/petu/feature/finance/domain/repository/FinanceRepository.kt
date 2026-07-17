package com.example.petu.feature.finance.domain.repository

import com.example.petu.feature.finance.data.db.CategoryTotal
import com.example.petu.feature.finance.data.model.Account
import com.example.petu.feature.finance.data.model.Txn
import kotlinx.coroutines.flow.Flow
import java.time.Instant

interface FinanceRepository {
    fun getActiveAccounts(): Flow<List<Account>>
    suspend fun upsertAccount(account: Account): Long
    suspend fun archiveAccount(id: Long)

    fun getAllTxns(): Flow<List<Txn>>
    fun getTxnsForRange(start: Instant, end: Instant): Flow<List<Txn>>
    fun getCategoryTotalsForRange(start: Instant, end: Instant): Flow<List<CategoryTotal>>
    suspend fun getTxnById(id: Long): Txn?
    suspend fun upsertTxn(txn: Txn): Long
    suspend fun deleteTxn(id: Long)

    /** Unfiltered snapshots - used by backup export. */
    suspend fun getAllAccountsSnapshot(): List<Account>
    suspend fun getAllTxnsSnapshot(): List<Txn>

    /** Used by backup import to restore a full snapshot. */
    suspend fun replaceAllAccounts(accounts: List<Account>)
    suspend fun replaceAllTxns(txns: List<Txn>)
}
