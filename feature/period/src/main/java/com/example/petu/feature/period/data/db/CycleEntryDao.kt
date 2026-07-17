package com.example.petu.feature.period.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import com.example.petu.feature.period.data.model.CycleEntry
import kotlinx.coroutines.flow.Flow

@Dao
interface CycleEntryDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entry: CycleEntry): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(entries: List<CycleEntry>)

    @Query("SELECT * FROM cycle_entries ORDER BY startDate DESC")
    fun getAll(): Flow<List<CycleEntry>>

    @Query("SELECT * FROM cycle_entries WHERE id = :id")
    suspend fun getById(id: Long): CycleEntry?

    @Query("DELETE FROM cycle_entries WHERE id = :id")
    suspend fun deleteById(id: Long)

    /** Unfiltered - used by backup export (see PeriodBackupContributor, a later slice). */
    @Query("SELECT * FROM cycle_entries")
    suspend fun getAllSnapshot(): List<CycleEntry>

    @Query("DELETE FROM cycle_entries")
    suspend fun deleteAll()

    /** Used by backup import to restore a full snapshot. */
    @Transaction
    suspend fun replaceAll(entries: List<CycleEntry>) {
        deleteAll()
        insertAll(entries)
    }
}
