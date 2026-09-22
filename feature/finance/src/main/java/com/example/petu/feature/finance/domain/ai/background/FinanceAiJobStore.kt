package com.example.petu.feature.finance.domain.ai.background

import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import com.example.petu.core.backup.AutoBackupScheduler
import com.example.petu.core.datastore.DataStoreFactory
import com.example.petu.feature.finance.data.model.Txn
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
enum class FinanceAiJobState { PENDING, PROCESSING, FAILED }

@Serializable
data class FinanceAiJob(
    val id: String,
    val txnId: Long,
    val titleModelId: String? = null,
    val categoryModelId: String? = null,
    val needsTitle: Boolean,
    val needsCategory: Boolean,
    val initialMerchant: String,
    val initialCategory: String,
    val initialCategorySource: String,
    val state: FinanceAiJobState = FinanceAiJobState.PENDING,
    val createdAt: Long = System.currentTimeMillis(),
    val lastError: String? = null,
)

@Singleton
class FinanceAiJobStore @Inject constructor(
    dataStoreFactory: DataStoreFactory,
    private val autoBackupScheduler: AutoBackupScheduler,
) {
    private val store = dataStoreFactory.forFeature("finance_ai_jobs")
    private val json = Json { ignoreUnknownKeys = true }

    val jobs: Flow<List<FinanceAiJob>> =
        store.data.map { prefs -> decode(prefs[JOBS_JSON]) }

    suspend fun enqueue(txn: Txn, plan: FinanceAiPlan): FinanceAiJob {
        val job = FinanceAiJob(
            id = UUID.randomUUID().toString(),
            txnId = txn.id,
            titleModelId = plan.titleModelId,
            categoryModelId = plan.categoryModelId,
            needsTitle = plan.needsTitle,
            needsCategory = plan.needsCategory,
            initialMerchant = txn.merchant,
            initialCategory = txn.category.name,
            initialCategorySource = txn.categorySource.name,
        )
        mutate { it + job }
        return job
    }

    suspend fun get(id: String): FinanceAiJob? = jobs.first().firstOrNull { it.id == id }

    suspend fun markProcessing(id: String) =
        mutate { list -> list.map { if (it.id == id) it.copy(state = FinanceAiJobState.PROCESSING, lastError = null) else it } }

    suspend fun markPending(id: String) =
        mutate { list -> list.map { if (it.id == id) it.copy(state = FinanceAiJobState.PENDING, lastError = null) else it } }

    suspend fun markFailed(id: String, message: String) =
        mutate { list ->
            list.map {
                if (it.id == id) it.copy(state = FinanceAiJobState.FAILED, lastError = message.take(300))
                else it
            }
        }

    suspend fun remove(id: String) = mutate { list -> list.filterNot { it.id == id } }

    suspend fun snapshot(): List<FinanceAiJob> = jobs.first()

    suspend fun replaceAll(items: List<FinanceAiJob>) {
        val safe = items.take(MAX_JOBS).map {
            it.copy(state = if (it.state == FinanceAiJobState.PROCESSING) FinanceAiJobState.PENDING else it.state)
        }
        store.edit { it[JOBS_JSON] = json.encodeToString(safe) }
        autoBackupScheduler.requestBackup()
    }

    private suspend fun mutate(transform: (List<FinanceAiJob>) -> List<FinanceAiJob>) {
        store.edit { prefs ->
            prefs[JOBS_JSON] = json.encodeToString(transform(decode(prefs[JOBS_JSON])).takeLast(MAX_JOBS))
        }
        autoBackupScheduler.requestBackup()
    }

    private fun decode(raw: String?): List<FinanceAiJob> =
        if (raw.isNullOrBlank()) emptyList()
        else runCatching { json.decodeFromString<List<FinanceAiJob>>(raw) }.getOrDefault(emptyList())

    private companion object {
        val JOBS_JSON = stringPreferencesKey("jobs_json")
        const val MAX_JOBS = 200
    }
}
