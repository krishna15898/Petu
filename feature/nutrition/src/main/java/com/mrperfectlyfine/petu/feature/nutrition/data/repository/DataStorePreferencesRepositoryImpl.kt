package com.mrperfectlyfine.petu.feature.nutrition.data.repository

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import com.mrperfectlyfine.petu.core.backup.AutoBackupScheduler
import com.mrperfectlyfine.petu.core.backup.BackupStateGate
import com.mrperfectlyfine.petu.feature.nutrition.domain.repository.UserPreferences
import com.mrperfectlyfine.petu.feature.nutrition.domain.repository.UserPreferencesRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject

class DataStorePreferencesRepositoryImpl @Inject constructor(
    private val dataStore: DataStore<Preferences>,
    private val autoBackupScheduler: AutoBackupScheduler,
    private val backupStateGate: BackupStateGate,
) : UserPreferencesRepository {

    private object Keys {
        val WEIGHT = stringPreferencesKey("weight")
        val HEIGHT = stringPreferencesKey("height")
        val AGE = stringPreferencesKey("age")
        val GENDER = stringPreferencesKey("gender")
        val ACTIVITY_LEVEL = stringPreferencesKey("activity_level")
        val GOAL = stringPreferencesKey("goal")
    }

    override val userPreferences: Flow<UserPreferences> = dataStore.data
        .map { preferences ->
            UserPreferences(
                weight = preferences[Keys.WEIGHT] ?: "",
                height = preferences[Keys.HEIGHT] ?: "",
                age = preferences[Keys.AGE] ?: "",
                gender = preferences[Keys.GENDER] ?: "Male",
                activityLevel = preferences[Keys.ACTIVITY_LEVEL] ?: "Sedentary",
                goal = preferences[Keys.GOAL] ?: "Maintain weight"
            )
        }

    override suspend fun updateTargetSettingInfo(
        weight: String,
        height: String,
        age: String,
        gender: String,
        activityLevel: String,
        goal: String
    ) = backupStateGate.withStableState {
        dataStore.edit { preferences ->
            preferences[Keys.WEIGHT] = weight
            preferences[Keys.HEIGHT] = height
            preferences[Keys.AGE] = age
            preferences[Keys.GENDER] = gender
            preferences[Keys.ACTIVITY_LEVEL] = activityLevel
            preferences[Keys.GOAL] = goal
        }
        autoBackupScheduler.requestBackup()
    }
}
