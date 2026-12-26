package com.mrperfectlyfine.petu.feature.finance.domain.categories

import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringSetPreferencesKey
import com.mrperfectlyfine.petu.core.backup.AutoBackupScheduler
import com.mrperfectlyfine.petu.core.backup.BackupStateGate
import com.mrperfectlyfine.petu.core.datastore.DataStoreFactory
import com.mrperfectlyfine.petu.feature.finance.data.model.Category
import com.mrperfectlyfine.petu.feature.finance.data.model.builtInCategoryForLabel
import com.mrperfectlyfine.petu.feature.finance.data.model.label
import com.mrperfectlyfine.petu.feature.finance.data.model.normalizeCustomCategoryLabel
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.map
import kotlinx.serialization.Serializable

private fun categoryKey(label: String) = label.lowercase(Locale.ROOT)

@Serializable
data class SpendCategoryChoices(
    val added: Set<String> = emptySet(),
    val hidden: Set<String> = emptySet(),
) {
    fun visibleLabels(previouslyUsed: Iterable<String>): List<String> =
        (Category.entries.map { it.label } + added + previouslyUsed)
            .map(::normalizeCustomCategoryLabel)
            .filter { it.isNotBlank() && categoryKey(it) !in hidden }
            .distinctBy(::categoryKey)
            .sortedBy(::categoryKey)

    fun validate() {
        val addedKeys = added.map(::categoryKey).toSet()
        require(added.none { it.isBlank() } && addedKeys.size == added.size &&
            hidden.none { it.isBlank() } && addedKeys.intersect(hidden).isEmpty()) {
            "Invalid spend categories in backup."
        }
    }

    fun withCategory(label: String, visible: Boolean): SpendCategoryChoices {
        val name = normalizeCustomCategoryLabel(label)
        require(name.isNotBlank())
        val key = categoryKey(name)
        val others = added.filterNot { categoryKey(it) == key }.toSet()
        return if (visible) {
            copy(added = if (builtInCategoryForLabel(name) == null) others + name else others, hidden = hidden - key)
        } else {
            copy(added = others, hidden = hidden + key)
        }
    }

    fun renamed(original: String, replacement: String, previouslyUsed: Iterable<String>): SpendCategoryChoices {
        val name = normalizeCustomCategoryLabel(replacement)
        val visible = visibleLabels(previouslyUsed)
        require(original in visible && name.isNotBlank())
        require(visible.none { it != original && it.equals(name, ignoreCase = true) })
        // Old transactions can supply the original name again, so hide it in the same write.
        return withCategory(original, false).withCategory(name, true)
    }
}

@Singleton
class SpendCategorySettings @Inject constructor(
    factory: DataStoreFactory,
    private val backups: AutoBackupScheduler,
    private val gate: BackupStateGate,
) {
    private val store = factory.forFeature("finance_categories")
    private val addedKey = stringSetPreferencesKey("added")
    private val hiddenKey = stringSetPreferencesKey("hidden")

    private fun choices(prefs: Preferences) = SpendCategoryChoices(prefs[addedKey].orEmpty(), prefs[hiddenKey].orEmpty())
    val preferences = store.data.map(::choices)

    suspend fun setVisible(label: String, visible: Boolean) = update { it.withCategory(label, visible) }

    suspend fun rename(original: String, replacement: String, previouslyUsed: List<String>) =
        update { it.renamed(original, replacement, previouslyUsed) }

    suspend fun restore(snapshot: SpendCategoryChoices) = update { snapshot }

    private suspend fun update(transform: (SpendCategoryChoices) -> SpendCategoryChoices) = gate.withStableState {
        store.edit { prefs ->
            val updated = transform(choices(prefs))
            prefs[addedKey] = updated.added
            prefs[hiddenKey] = updated.hidden
        }
        backups.requestBackup()
    }
}
