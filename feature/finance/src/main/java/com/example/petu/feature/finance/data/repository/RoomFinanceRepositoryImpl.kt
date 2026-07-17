package com.example.petu.feature.finance.data.repository

import com.example.petu.feature.finance.data.db.AccountDao
import com.example.petu.feature.finance.data.db.CategoryTotal
import com.example.petu.feature.finance.data.db.TxnDao
import com.example.petu.feature.finance.data.model.Account
import com.example.petu.feature.finance.data.model.Txn
import com.example.petu.feature.finance.domain.repository.FinanceRepository
import kotlinx.coroutines.flow.Flow
import java.time.Instant
import javax.inject.Inject

class RoomFinanceRepositoryImpl @Inject constructor(
    private val accountDao: AccountDao,
    private val txnDao: TxnDao,
) : FinanceRepository {

    override fun getActiveAccounts(): Flow<List<Account>> = accountDao.getActive()
    override suspend fun upsertAccount(account: Account): Long = accountDao.upsert(account)
    override suspend fun archiveAccount(id: Long) = accountDao.archive(id)

    override fun getAllTxns(): Flow<List<Txn>> = txnDao.getAll()
    override fun getTxnsForRange(start: Instant, end: Instant): Flow<List<Txn>> = txnDao.getForRange(start, end)
    override fun getCategoryTotalsForRange(start: Instant, end: Instant): Flow<List<CategoryTotal>> =
        txnDao.getCategoryTotalsForRange(start, end)
    override suspend fun getTxnById(id: Long): Txn? = txnDao.getById(id)
    override suspend fun upsertTxn(txn: Txn): Long = txnDao.upsert(txn)
    override suspend fun deleteTxn(id: Long) = txnDao.deleteById(id)

    override suspend fun getAllAccountsSnapshot(): List<Account> = accountDao.getAllSnapshot()
    override suspend fun getAllTxnsSnapshot(): List<Txn> = txnDao.getAllSnapshot()

    override suspend fun replaceAllAccounts(accounts: List<Account>) = accountDao.replaceAll(accounts)
    override suspend fun replaceAllTxns(txns: List<Txn>) = txnDao.replaceAll(txns)
}
