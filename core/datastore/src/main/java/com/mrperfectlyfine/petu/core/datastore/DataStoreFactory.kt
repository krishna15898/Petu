package com.mrperfectlyfine.petu.core.datastore

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.preferencesDataStoreFile
import dagger.hilt.android.qualifiers.ApplicationContext
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class DataStoreFactory @Inject constructor(
    @param:ApplicationContext private val context: Context,
) {
    private val stores = ConcurrentHashMap<String, DataStore<Preferences>>()

    /** Memoized per [name] so the same file is never opened by two DataStore instances. */
    fun forFeature(name: String): DataStore<Preferences> =
        stores.getOrPut(name) {
            PreferenceDataStoreFactory.create(
                produceFile = { context.preferencesDataStoreFile(name) },
            )
        }
}
