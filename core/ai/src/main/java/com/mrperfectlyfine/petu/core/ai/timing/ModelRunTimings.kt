package com.mrperfectlyfine.petu.core.ai.timing

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import com.mrperfectlyfine.petu.core.datastore.DataStoreFactory
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

@Serializable
data class ModelRunTiming(
    val modelId: String,
    val taskId: String,
    val elapsedMillis: Long,
    val succeeded: Boolean,
)

data class RunTimingAverage(val count: Int, val averageMillis: Double, val failed: Int)

/** Completion order is preserved; each model/task retains its last ten samples. */
fun List<ModelRunTiming>.averageFor(modelId: String, taskId: String? = null): RunTimingAverage? {
    val recent = filter { it.modelId == modelId && (taskId == null || it.taskId == taskId) }.takeLast(10)
    if (recent.isEmpty()) return null
    return RunTimingAverage(recent.size, recent.map { it.elapsedMillis.toDouble() }.average(), recent.count { !it.succeeded })
}

internal fun retainRecentTimings(runs: List<ModelRunTiming>): List<ModelRunTiming> {
    val counts = mutableMapOf<Pair<String, String>, Int>()
    return runs.asReversed().filter {
        val key = it.modelId to it.taskId
        val count = counts.getOrDefault(key, 0)
        counts[key] = count + 1
        count < 10
    }.asReversed()
}

/** Device performance cache: no prompts, output, photos, accounts or backup payload. */
@Singleton
class ModelRunTimings internal constructor(private val store: DataStore<Preferences>) {
    @Inject constructor(factory: DataStoreFactory) : this(factory.forFeature("ai_run_timings"))

    private val key = stringPreferencesKey("completed_runs_v1")
    private val json = Json { ignoreUnknownKeys = true }
    val runs = store.data.catch { error ->
        if (error is IOException) emit(androidx.datastore.preferences.core.emptyPreferences()) else throw error
    }.map { decode(it[key]) }

    suspend fun record(modelId: String, taskId: String, elapsedMillis: Long, succeeded: Boolean) {
        require(elapsedMillis >= 0)
        store.edit { prefs ->
            prefs[key] = json.encodeToString(retainRecentTimings(decode(prefs[key]) +
                ModelRunTiming(modelId, taskId, elapsedMillis, succeeded)))
        }
    }

    private fun decode(value: String?): List<ModelRunTiming> = try {
        value?.let { json.decodeFromString<List<ModelRunTiming>>(it) }.orEmpty()
            .filter { it.elapsedMillis >= 0 }
    } catch (_: SerializationException) {
        // A damaged derived cache must not break model selection or an AI result.
        emptyList()
    }
}
