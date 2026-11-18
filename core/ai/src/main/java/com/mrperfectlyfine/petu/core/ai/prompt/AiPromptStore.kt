package com.mrperfectlyfine.petu.core.ai.prompt

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.RoomDatabase
import androidx.room.Transaction
import androidx.room.Upsert
import com.mrperfectlyfine.petu.core.database.buildPetuDatabase
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.serialization.Serializable
import javax.inject.Inject
import javax.inject.Singleton

@Serializable
@Entity(tableName = "ai_prompt_overrides")
data class AiPromptOverride(
    @PrimaryKey val taskId: String,
    val instructions: String,
    val baseVersion: Int,
) {
    internal fun validate() {
        require(taskId.matches(Regex("[a-z][a-z0-9_]{0,39}\\.[a-z][a-z0-9_]{0,79}")))
        require(baseVersion > 0)
        require(instructions.isNotBlank() && instructions.length <= MAX_LENGTH)
    }

    companion object {
        const val MAX_LENGTH = 8_000

        fun validateSnapshot(overrides: List<AiPromptOverride>) {
            require(overrides.size <= 64 && overrides.distinctBy { it.taskId }.size == overrides.size)
            overrides.forEach(AiPromptOverride::validate)
        }
    }
}

@Dao
internal interface AiPromptDao {
    @Query("SELECT * FROM ai_prompt_overrides WHERE taskId = :taskId")
    suspend fun get(taskId: String): AiPromptOverride?

    @Query("SELECT * FROM ai_prompt_overrides ORDER BY taskId")
    fun observe(): Flow<List<AiPromptOverride>>

    @Upsert
    suspend fun upsert(prompt: AiPromptOverride)

    @Upsert
    suspend fun upsert(overrides: List<AiPromptOverride>)

    @Query("DELETE FROM ai_prompt_overrides WHERE taskId = :taskId")
    suspend fun delete(taskId: String)

    @Query("DELETE FROM ai_prompt_overrides")
    suspend fun deleteAll()

    @Transaction
    suspend fun replaceAll(overrides: List<AiPromptOverride>) {
        deleteAll()
        upsert(overrides)
    }
}

@Database(entities = [AiPromptOverride::class], version = 1, exportSchema = true)
internal abstract class AiPromptDatabase : RoomDatabase() {
    abstract fun prompts(): AiPromptDao
}

@Singleton
class AiPromptStore @Inject constructor(@ApplicationContext context: Context) {
    private val dao by lazy { context.buildPetuDatabase<AiPromptDatabase>("ai_prompts.db").prompts() }

    fun observe(): Flow<List<AiPromptOverride>> = dao.observe()

    suspend fun get(taskId: String): AiPromptOverride? = dao.get(taskId)

    suspend fun save(prompt: AiPromptOverride) {
        prompt.validate()
        dao.upsert(prompt)
    }

    suspend fun reset(taskId: String) = dao.delete(taskId)

    suspend fun restore(overrides: List<AiPromptOverride>) {
        AiPromptOverride.validateSnapshot(overrides)
        dao.replaceAll(overrides)
    }
}
