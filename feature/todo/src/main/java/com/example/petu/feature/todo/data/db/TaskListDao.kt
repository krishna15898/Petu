package com.example.petu.feature.todo.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.example.petu.feature.todo.data.model.TaskList
import kotlinx.coroutines.flow.Flow

@Dao
interface TaskListDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(taskList: TaskList): Long

    @Query("SELECT * FROM task_lists WHERE isArchived = 0 ORDER BY `order` ASC")
    fun getAllActive(): Flow<List<TaskList>>

    @Query("SELECT * FROM task_lists WHERE id = :id")
    suspend fun getById(id: Long): TaskList?

    @Query("UPDATE task_lists SET isArchived = 1 WHERE id = :id")
    suspend fun archive(id: Long)
}
