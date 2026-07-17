package com.example.petu.feature.todo.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.example.petu.feature.todo.data.model.Task
import kotlinx.coroutines.flow.Flow

@Dao
interface TaskDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(task: Task): Long

    @Query("SELECT * FROM tasks WHERE listId = :listId AND completedAt IS NULL ORDER BY dueAt ASC")
    fun getOpenForList(listId: Long): Flow<List<Task>>

    @Query("SELECT * FROM tasks WHERE completedAt IS NULL ORDER BY dueAt ASC")
    fun getAllOpen(): Flow<List<Task>>

    @Query("SELECT * FROM tasks WHERE id = :id")
    suspend fun getById(id: Long): Task?

    /** One-shot (not a Flow) - used by the reminder-sync worker, not by UI observation. */
    @Query("SELECT * FROM tasks WHERE completedAt IS NULL AND dueAt IS NOT NULL AND reminderOffsetMin IS NOT NULL ORDER BY dueAt ASC")
    suspend fun getOpenWithReminders(): List<Task>

    @Query("DELETE FROM tasks WHERE id = :id")
    suspend fun deleteById(id: Long)
}
