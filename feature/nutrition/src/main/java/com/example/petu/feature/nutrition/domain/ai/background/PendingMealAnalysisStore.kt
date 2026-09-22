package com.example.petu.feature.nutrition.domain.ai.background

import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import com.example.petu.core.backup.AutoBackupScheduler
import com.example.petu.core.datastore.DataStoreFactory
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

@Serializable
enum class PendingMealAnalysisState { PENDING, PROCESSING, FAILED }

@Serializable
data class PendingMealAnalysis(
    val id: String,
    val description: String,
    val timestamp: Long,
    val modelId: String,
    val state: PendingMealAnalysisState = PendingMealAnalysisState.PENDING,
    val createdAt: Long = System.currentTimeMillis(),
    val lastError: String? = null,
)

@Singleton
class PendingMealAnalysisStore @Inject constructor(
    dataStoreFactory: DataStoreFactory,
    private val autoBackupScheduler: AutoBackupScheduler,
) {
    private val store = dataStoreFactory.forFeature("nutrition_ai_jobs")
    private val json = Json { ignoreUnknownKeys = true }

    val jobs: Flow<List<PendingMealAnalysis>> =
        store.data.map { prefs -> decode(prefs[JOBS_JSON]) }

    suspend fun enqueue(description: String, timestamp: Long, modelId: String): PendingMealAnalysis {
        val job = PendingMealAnalysis(
            id = UUID.randomUUID().toString(),
            description = description.trim().take(MAX_DESCRIPTION_CHARS),
            timestamp = timestamp,
            modelId = modelId,
        )
        mutate { it + job }
        return job
    }

    suspend fun get(id: String): PendingMealAnalysis? = jobs.first().firstOrNull { it.id == id }

    suspend fun markProcessing(id: String) =
        mutate { list ->
            list.map { if (it.id == id) it.copy(state = PendingMealAnalysisState.PROCESSING, lastError = null) else it }
        }

    suspend fun markPending(id: String) =
        mutate { list ->
            list.map { if (it.id == id) it.copy(state = PendingMealAnalysisState.PENDING, lastError = null) else it }
        }

    suspend fun markFailed(id: String, message: String) =
        mutate { list ->
            list.map {
                if (it.id == id) it.copy(state = PendingMealAnalysisState.FAILED, lastError = message.take(300))
                else it
            }
        }

    suspend fun remove(id: String) = mutate { list -> list.filterNot { it.id == id } }

    suspend fun snapshot(): List<PendingMealAnalysis> = jobs.first()

    suspend fun replaceAll(items: List<PendingMealAnalysis>) {
        val safe = items.take(MAX_JOBS).map {
            it.copy(
                description = it.description.take(MAX_DESCRIPTION_CHARS),
                state = if (it.state == PendingMealAnalysisState.PROCESSING) PendingMealAnalysisState.PENDING else it.state,
            )
        }
        store.edit { it[JOBS_JSON] = json.encodeToString(safe) }
        autoBackupScheduler.requestBackup()
    }

    private suspend fun mutate(transform: (List<PendingMealAnalysis>) -> List<PendingMealAnalysis>) {
        store.edit { prefs ->
            val next = transform(decode(prefs[JOBS_JSON])).takeLast(MAX_JOBS)
            prefs[JOBS_JSON] = json.encodeToString(next)
        }
        autoBackupScheduler.requestBackup()
    }

    private fun decode(raw: String?): List<PendingMealAnalysis> =
        if (raw.isNullOrBlank()) emptyList()
        else runCatching { json.decodeFromString<List<PendingMealAnalysis>>(raw) }.getOrDefault(emptyList())

    private companion object {
        val JOBS_JSON = stringPreferencesKey("jobs_json")
        const val MAX_JOBS = 100
        const val MAX_DESCRIPTION_CHARS = 4_000
    }
}
