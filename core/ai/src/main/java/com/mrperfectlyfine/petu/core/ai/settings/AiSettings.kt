package com.mrperfectlyfine.petu.core.ai.settings

import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import com.mrperfectlyfine.petu.core.ai.catalog.ModelCatalog
import com.mrperfectlyfine.petu.core.datastore.DataStoreFactory
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

private object Keys {
    val USE_SAME_MODEL_FOR_ALL = booleanPreferencesKey("use_same_model_for_all")
    fun miniAppModel(app: AiMiniApp) = stringPreferencesKey("mini_app_model_${app.id}")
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

    val modelSelection: Flow<AiModelSelection> = store.data.map { preferences ->
        // Re-read after first-use migration so a concurrent import/choice wins.
        val current = if (preferences[Keys.DEFAULT_MODEL_ID] == null) {
            seedDefaultModelId()
            store.data.first()
        } else preferences
        AiModelSelection(
            defaultModelId = checkNotNull(current[Keys.DEFAULT_MODEL_ID]),
            useSameModelForAll = current[Keys.USE_SAME_MODEL_FOR_ALL] ?: true,
            miniAppModelIds = AiMiniApp.entries.mapNotNull { app ->
                current[Keys.miniAppModel(app)]?.let { app to it }
            }.toMap(),
        )
    }

    fun modelIdFor(miniApp: AiMiniApp): Flow<String> = modelSelection.map { it.modelIdFor(miniApp) }

    /** Resolve the target inside the transaction, rather than trusting stale screen state. */
    suspend fun selectModel(miniApp: AiMiniApp, modelId: String) {
        require(modelId.isNotBlank())
        store.edit {
            if (it[Keys.USE_SAME_MODEL_FOR_ALL] != false) it[Keys.DEFAULT_MODEL_ID] = modelId
            else it[Keys.miniAppModel(miniApp)] = modelId
        }
    }

    suspend fun setUseSameModelForAll(enabled: Boolean, miniApp: AiMiniApp) {
        seedDefaultModelId()
        store.edit {
            val default = checkNotNull(it[Keys.DEFAULT_MODEL_ID])
            if (enabled && it[Keys.USE_SAME_MODEL_FOR_ALL] == false) {
                it[Keys.DEFAULT_MODEL_ID] = it[Keys.miniAppModel(miniApp)] ?: default
            }
            if (!enabled) AiMiniApp.entries.forEach { app ->
                if (it[Keys.miniAppModel(app)] == null) it[Keys.miniAppModel(app)] = default
            }
            it[Keys.USE_SAME_MODEL_FOR_ALL] = enabled
        }
    }

    /** Complete atomic replacement; old archives clear all newer per-mini-app choices. */
    suspend fun restoreModelSelection(selection: AiModelSelection) {
        require(selection.defaultModelId.isNotBlank())
        require(selection.miniAppModelIds.values.all { it.isNotBlank() })
        store.edit {
            it[Keys.DEFAULT_MODEL_ID] = selection.defaultModelId
            it[Keys.USE_SAME_MODEL_FOR_ALL] = selection.useSameModelForAll
            AiMiniApp.entries.forEach { app ->
                val modelId = selection.miniAppModelIds[app]
                if (modelId == null) it.remove(Keys.miniAppModel(app)) else it[Keys.miniAppModel(app)] = modelId
            }
        }
    }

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
