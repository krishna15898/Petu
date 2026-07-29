package com.example.petu.feature.period.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import com.example.petu.feature.period.data.model.SymptomLog
import com.example.petu.feature.period.data.model.SymptomTag
import kotlinx.coroutines.flow.Flow
import java.time.LocalDate

@Dao
interface SymptomLogDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(log: SymptomLog): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(logs: List<SymptomLog>)

    @Query("SELECT * FROM symptom_logs WHERE date = :date ORDER BY id ASC")
    fun getForDate(date: LocalDate): Flow<List<SymptomLog>>

    /** A one-shot, non-reactive lookup - used to decide insert-vs-delete right before
     * acting on it, instead of trusting a possibly-stale UI-held row id (see
     * SymptomLogViewModel.onTagToggled's mutex-guarded section). */
    @Query("SELECT * FROM symptom_logs WHERE date = :date AND tag = :tag LIMIT 1")
    suspend fun getForDateAndTag(date: LocalDate, tag: SymptomTag): SymptomLog?

    @Query("SELECT * FROM symptom_logs ORDER BY date DESC")
    fun getAll(): Flow<List<SymptomLog>>

    @Query("DELETE FROM symptom_logs WHERE id = :id")
    suspend fun deleteById(id: Long)

    /** Unfiltered - used by backup export (see PeriodBackupContributor, a later slice). */
    @Query("SELECT * FROM symptom_logs")
    suspend fun getAllSnapshot(): List<SymptomLog>

    @Query("DELETE FROM symptom_logs")
    suspend fun deleteAll()

    /** Used by backup import to restore a full snapshot. */
    @Transaction
    suspend fun replaceAll(logs: List<SymptomLog>) {
        deleteAll()
        insertAll(logs)
    }
}
