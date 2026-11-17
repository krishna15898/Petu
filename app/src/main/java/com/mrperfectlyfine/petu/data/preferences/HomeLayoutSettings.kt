package com.mrperfectlyfine.petu.data.preferences

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import com.mrperfectlyfine.petu.core.miniapp.DashboardWidgetSize
import kotlinx.coroutines.flow.map
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import javax.inject.Inject
import javax.inject.Singleton

@Serializable
data class HomeLayout(
    val widgetOrder: List<String> = emptyList(),
    val hiddenWidgets: Set<String> = emptySet(),
    val widgetSizes: Map<String, DashboardWidgetSize> = emptyMap(),
    val shortcutOrder: List<String> = emptyList(),
) {
    fun validate() {
        listOf(widgetOrder, hiddenWidgets.toList(), widgetSizes.keys.toList(), shortcutOrder).forEach { ids ->
            require(ids.size <= 32 && ids.distinct().size == ids.size && ids.all { Regex("[a-z][a-z0-9_-]{0,39}").matches(it) }) {
                "Invalid Home layout in backup."
            }
        }
    }
}

@Singleton
class HomeLayoutSettings @Inject constructor(private val store: DataStore<Preferences>) {
    private val key = stringPreferencesKey("home_layout")
    private val json = Json { ignoreUnknownKeys = true }
    val layout = store.data.map { read(it) }

    suspend fun update(change: (HomeLayout) -> HomeLayout) {
        store.edit { settings ->
            val layout = change(read(settings))
            layout.validate()
            settings[key] = json.encodeToString(layout)
        }
    }

    suspend fun restore(layout: HomeLayout) = update { layout }

    private fun read(preferences: Preferences): HomeLayout =
        preferences[key]?.let { json.decodeFromString<HomeLayout>(it) } ?: HomeLayout()
}
