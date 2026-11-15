package com.mrperfectlyfine.petu.feature.finance.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import com.mrperfectlyfine.petu.feature.finance.data.model.Account
import kotlinx.coroutines.flow.Flow

@Dao
interface AccountDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(account: Account): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(accounts: List<Account>)

    @Query("SELECT * FROM accounts WHERE isArchived = 0 ORDER BY id ASC")
    fun getActive(): Flow<List<Account>>

    /** Historical transactions must remain filterable even after an account is archived. */
    @Query("SELECT * FROM accounts ORDER BY id ASC")
    fun observeAll(): Flow<List<Account>>

    /** Matches a parsed SMS/notification's account reference (e.g. "1234") to an existing account. */
    @Query("SELECT * FROM accounts WHERE accountTail = :tail AND isArchived = 0 LIMIT 1")
    suspend fun findByTail(tail: String): Account?

    @Query("UPDATE accounts SET isArchived = 1 WHERE id = :id")
    suspend fun archive(id: Long)

    /** Unfiltered - used by backup export. */
    @Query("SELECT * FROM accounts")
    suspend fun getAllSnapshot(): List<Account>

    @Query("DELETE FROM accounts")
    suspend fun deleteAll()

    /** Used by backup import to restore a full snapshot. */
    @Transaction
    suspend fun replaceAll(accounts: List<Account>) {
        deleteAll()
        insertAll(accounts)
    }
}
