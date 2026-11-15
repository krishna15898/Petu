package com.mrperfectlyfine.petu.data.preferences

import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import com.mrperfectlyfine.petu.core.datastore.DataStoreFactory
import kotlinx.coroutines.flow.first
import javax.inject.Inject
import javax.inject.Singleton

/** Installation-local introduction state; deliberately outside portable user backups. */
@Singleton
class WalkthroughSettings @Inject constructor(factory: DataStoreFactory) {
    private val store = factory.forFeature("walkthrough")
    private val completed = booleanPreferencesKey("completed")
    suspend fun isCompleted(): Boolean = store.data.first()[completed] ?: false
    suspend fun complete() { store.edit { it[completed] = true } }
}
