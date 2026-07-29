package com.example.petu.feature.investments.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import com.example.petu.feature.investments.data.model.Liability
import kotlinx.coroutines.flow.Flow

@Dao
interface LiabilityDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(liability: Liability): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(liabilities: List<Liability>)

    @Query("SELECT * FROM liabilities WHERE isArchived = 0 ORDER BY id ASC")
    fun getActive(): Flow<List<Liability>>

    @Query("SELECT * FROM liabilities WHERE id = :id")
    suspend fun getById(id: Long): Liability?

    @Query("UPDATE liabilities SET isArchived = 1 WHERE id = :id")
    suspend fun archive(id: Long)

    /** Matches a parsed liability statement's account reference to an existing liability. */
    @Query("SELECT * FROM liabilities WHERE accountTail = :tail AND isArchived = 0 LIMIT 1")
    suspend fun findByAccountTail(tail: String): Liability?

    /** Unfiltered - used by backup export. */
    @Query("SELECT * FROM liabilities")
    suspend fun getAllSnapshot(): List<Liability>

    @Query("DELETE FROM liabilities")
    suspend fun deleteAll()

    /** Used by backup import to restore a full snapshot. */
    @Transaction
    suspend fun replaceAll(liabilities: List<Liability>) {
        deleteAll()
        insertAll(liabilities)
    }
}
