package com.mrperfectlyfine.petu.feature.finance.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import com.mrperfectlyfine.petu.feature.finance.data.model.Category
import com.mrperfectlyfine.petu.feature.finance.data.model.Direction
import com.mrperfectlyfine.petu.feature.finance.data.model.Txn
import kotlinx.coroutines.flow.Flow
import java.time.Instant

data class CategoryTotal(
    val category: Category,
    val customCategory: String?,
    val total: Long,
)

val CategoryTotal.displayLabel: String
    get() = customCategory?.trim()?.takeIf { it.isNotEmpty() }
        ?: category.name.lowercase().replace('_', ' ').replaceFirstChar { it.uppercase() }

@Dao
interface TxnDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(txn: Txn): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(txns: List<Txn>)

    @Query("SELECT * FROM txns ORDER BY occurredAt DESC")
    fun getAll(): Flow<List<Txn>>

    @Query("SELECT DISTINCT customCategory FROM txns WHERE customCategory IS NOT NULL ORDER BY customCategory")
    fun observeCustomCategories(): Flow<List<String>>

    @Query("SELECT * FROM txns WHERE occurredAt BETWEEN :start AND :end ORDER BY occurredAt DESC")
    fun getForRange(start: Instant, end: Instant): Flow<List<Txn>>

    @Query(
        "SELECT category, customCategory, SUM(amountMinor) as total FROM txns " +
            "WHERE direction = 'DEBIT' AND occurredAt BETWEEN :start AND :end " +
            "GROUP BY category, customCategory ORDER BY total DESC",
    )
    fun getCategoryTotalsForRange(start: Instant, end: Instant): Flow<List<CategoryTotal>>

    @Query("SELECT * FROM txns WHERE id = :id")
    suspend fun getById(id: Long): Txn?

    @Query(
        "SELECT * FROM txns WHERE source != 'NEARBY_SPLIT' AND direction = :direction " +
            "AND COALESCE(originalAmountMinor, amountMinor) = :amountMinor " +
            "AND occurredAt BETWEEN :start AND :end " +
            "AND ((:accountId IS NOT NULL AND accountId = :accountId) OR " +
            "(:accountId IS NULL AND :merchantNormalized != '' AND merchantNormalized != '' AND " +
            "(merchantNormalized = :merchantNormalized OR merchantNormalized LIKE '%' || :merchantNormalized || '%' " +
            "OR :merchantNormalized LIKE '%' || merchantNormalized || '%'))) " +
            "LIMIT 1",
    )
    suspend fun findNearby(
        direction: Direction,
        amountMinor: Long,
        accountId: Long?,
        merchantNormalized: String,
        start: Instant,
        end: Instant,
    ): Txn?

    @Query("DELETE FROM txns WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("SELECT * FROM txns")
    suspend fun getAllSnapshot(): List<Txn>

    @Query("SELECT * FROM txns WHERE splitGroupId IS NOT NULL")
    fun observeSplitTxns(): Flow<List<Txn>>

    @Query("SELECT * FROM txns WHERE splitGroupId IS NOT NULL")
    suspend fun splitSnapshot(): List<Txn>

    @Query("SELECT * FROM txns WHERE aiAnalysisStatus IS NOT NULL")
    suspend fun getPendingAiSnapshot(): List<Txn>

    @Query("DELETE FROM txns")
    suspend fun deleteAll()

    @Transaction
    suspend fun replaceAll(txns: List<Txn>) {
        deleteAll()
        insertAll(txns)
    }
}
