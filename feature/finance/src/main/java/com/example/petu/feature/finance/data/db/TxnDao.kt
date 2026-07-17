package com.example.petu.feature.finance.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import com.example.petu.feature.finance.data.model.Category
import com.example.petu.feature.finance.data.model.Txn
import kotlinx.coroutines.flow.Flow
import java.time.Instant

data class CategoryTotal(val category: Category, val total: Long)

@Dao
interface TxnDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(txn: Txn): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(txns: List<Txn>)

    @Query("SELECT * FROM txns ORDER BY occurredAt DESC")
    fun getAll(): Flow<List<Txn>>

    @Query("SELECT * FROM txns WHERE occurredAt BETWEEN :start AND :end ORDER BY occurredAt DESC")
    fun getForRange(start: Instant, end: Instant): Flow<List<Txn>>

    @Query(
        "SELECT category, SUM(amountMinor) as total FROM txns " +
            "WHERE direction = 'DEBIT' AND occurredAt BETWEEN :start AND :end " +
            "GROUP BY category ORDER BY total DESC",
    )
    fun getCategoryTotalsForRange(start: Instant, end: Instant): Flow<List<CategoryTotal>>

    @Query("SELECT * FROM txns WHERE id = :id")
    suspend fun getById(id: Long): Txn?

    @Query("DELETE FROM txns WHERE id = :id")
    suspend fun deleteById(id: Long)

    /** Unfiltered - used by backup export. */
    @Query("SELECT * FROM txns")
    suspend fun getAllSnapshot(): List<Txn>

    @Query("DELETE FROM txns")
    suspend fun deleteAll()

    /** Used by backup import to restore a full snapshot. */
    @Transaction
    suspend fun replaceAll(txns: List<Txn>) {
        deleteAll()
        insertAll(txns)
    }
}
