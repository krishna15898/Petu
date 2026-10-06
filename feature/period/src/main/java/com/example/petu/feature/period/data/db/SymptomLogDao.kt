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

    /** A one-shot lookup for callers that need the persisted row rather than a draft. */
    @Query("SELECT * FROM symptom_logs WHERE date = :date AND tag = :tag LIMIT 1")
    suspend fun getForDateAndTag(date: LocalDate, tag: SymptomTag): SymptomLog?

    @Query("SELECT * FROM symptom_logs ORDER BY date DESC")
    fun getAll(): Flow<List<SymptomLog>>

    @Query("DELETE FROM symptom_logs WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("SELECT * FROM symptom_logs WHERE date = :date ORDER BY id ASC")
    suspend fun getForDateSnapshot(date: LocalDate): List<SymptomLog>

    @Query("DELETE FROM symptom_logs WHERE date = :date")
    suspend fun deleteForDate(date: LocalDate)

    /** Reuses surviving row IDs and collapses any older duplicate tags in one transaction. */
    @Transaction
    suspend fun replaceForDate(date: LocalDate, tags: Set<SymptomTag>, note: String?) {
        val existingByTag = getForDateSnapshot(date).groupBy { it.tag }
        val replacement = SymptomTag.entries.filter { it in tags }.map { tag ->
            SymptomLog(id = existingByTag[tag]?.first()?.id ?: 0, date = date, tag = tag, note = note)
        }
        deleteForDate(date)
        insertAll(replacement)
    }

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
