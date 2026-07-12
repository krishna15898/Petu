package com.example.petu.core.ai.settings

import androidx.datastore.preferences.core.booleanPreferencesKey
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
    val FINANCE_ONLINE_LLM_ALLOWED = booleanPreferencesKey("finance_online_llm_allowed")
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
        val seeded = legacyId?.let { ModelCatalog.find(it)?.id } ?: ModelCatalog.default.id
        setDefaultModelId(seeded)
        return seeded
    }

    suspend fun setDefaultModelId(modelId: String) {
        store.edit { it[Keys.DEFAULT_MODEL_ID] = modelId }
    }

    val financeOnlineLlmAllowed: Flow<Boolean> = store.data.map { it[Keys.FINANCE_ONLINE_LLM_ALLOWED] ?: false }

    suspend fun setFinanceOnlineLlmAllowed(allowed: Boolean) {
        store.edit { it[Keys.FINANCE_ONLINE_LLM_ALLOWED] = allowed }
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
