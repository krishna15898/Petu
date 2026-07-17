package com.example.petu.feature.todo.data.db

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import com.example.petu.feature.todo.data.model.Task
import com.example.petu.feature.todo.data.model.TaskList

@Database(entities = [TaskList::class, Task::class], version = 1, exportSchema = false)
@TypeConverters(TodoConverters::class)
abstract class TodoDatabase : RoomDatabase() {
    abstract fun taskListDao(): TaskListDao
    abstract fun taskDao(): TaskDao
}
