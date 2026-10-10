package com.example.petu.core.ai.settings

import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import com.example.petu.core.ai.catalog.ModelCatalog
import com.example.petu.core.datastore.DataStoreFactory
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

private object Keys {
    val DEFAULT_MODEL_ID = stringPreferencesKey("default_model_id")
    val OPENAI_COMPAT_MODEL_ID = stringPreferencesKey("openai_compat_model_id")
    fun taskOverride(taskId: String) = stringPreferencesKey("override_$taskId")
}

/** Legacy key from the shell "settings" DataStore - read once to seed [defaultModelId], then ignored. */
private val LEGACY_SELECTED_MODEL_ID = stringPreferencesKey("selected_model_id")

@Singleton
class AiSettings @Inject constructor(
    dataStoreFactory: DataStoreFactory,
) {
    private val store = dataStoreFactory.forFeature("ai")
    private val legacySettingsStore = dataStoreFactory.forFeature("settings")

    val defaultModelId: Flow<String> = store.data.map { it[Keys.DEFAULT_MODEL_ID] }
        .map { it ?: seedDefaultModelId() }

    private suspend fun seedDefaultModelId(): String {
        val legacyId = legacySettingsStore.data.first()[LEGACY_SELECTED_MODEL_ID]
        // Preserve an unavailable legacy choice too, so routing can ask the user
        // to replace it instead of silently choosing a different provider.
        val seeded = legacyId ?: ModelCatalog.default.id
        val preferences = store.edit {
            // Import or a user choice may have populated this key while the legacy
            // store was being read. Never overwrite that newer explicit choice.
            if (it[Keys.DEFAULT_MODEL_ID] == null) it[Keys.DEFAULT_MODEL_ID] = seeded
        }
        return checkNotNull(preferences[Keys.DEFAULT_MODEL_ID])
    }

    suspend fun setDefaultModelId(modelId: String) {
        store.edit { it[Keys.DEFAULT_MODEL_ID] = modelId }
    }

    val openAiCompatModelId: Flow<String?> = store.data.map { it[Keys.OPENAI_COMPAT_MODEL_ID] }

    suspend fun setOpenAiCompatModelId(modelId: String) {
        store.edit { it[Keys.OPENAI_COMPAT_MODEL_ID] = modelId }
    }

    fun taskOverride(taskId: String): Flow<String?> = store.data.map { it[Keys.taskOverride(taskId)] }

    suspend fun setTaskOverride(taskId: String, modelId: String?) {
        store.edit {
            if (modelId == null) it.remove(Keys.taskOverride(taskId)) else it[Keys.taskOverride(taskId)] = modelId
        }
    }
}
