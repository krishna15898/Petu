package com.mrperfectlyfine.petu.feature.finance.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import com.mrperfectlyfine.petu.feature.finance.data.model.CategoryRule
import kotlinx.coroutines.flow.Flow

@Dao
interface CategoryRuleDao {
    @Query("SELECT * FROM category_rules WHERE merchantNormalized = :merchantNormalized")
    suspend fun get(merchantNormalized: String): CategoryRule?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(rule: CategoryRule)

    @Query("SELECT * FROM category_rules ORDER BY merchantNormalized ASC")
    fun getAll(): Flow<List<CategoryRule>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(rules: List<CategoryRule>)

    /** Unfiltered - used by backup export. */
    @Query("SELECT * FROM category_rules")
    suspend fun getAllSnapshot(): List<CategoryRule>

    @Query("DELETE FROM category_rules")
    suspend fun deleteAll()

    /** Used by backup import to restore a full snapshot. */
    @Transaction
    suspend fun replaceAll(rules: List<CategoryRule>) {
        deleteAll()
        insertAll(rules)
    }
}
