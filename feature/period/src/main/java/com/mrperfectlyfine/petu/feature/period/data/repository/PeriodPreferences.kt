package com.mrperfectlyfine.petu.feature.period.data.repository

import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import com.mrperfectlyfine.petu.core.datastore.DataStoreFactory
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

private object Keys {
    val AVERAGE_CYCLE_LENGTH_OVERRIDE_DAYS = intPreferencesKey("average_cycle_length_override_days")
    val AVERAGE_PERIOD_LENGTH_OVERRIDE_DAYS = intPreferencesKey("average_period_length_override_days")
}

/**
 * User overrides for CycleCalculator's computed averages (see 04-feature-specs/
 * period-tracker.md's "Period settings" screen). Feature-owned, not hoisted to a
 * :core module - these overrides are period-specific, same reasoning as nutrition's
 * UserPreferencesRepository staying in :feature:nutrition.
 */
@Singleton
class PeriodPreferences @Inject constructor(
    dataStoreFactory: DataStoreFactory,
) {
    private val store = dataStoreFactory.forFeature("period")

    val averageCycleLengthOverrideDays: Flow<Int?> = store.data.map { it[Keys.AVERAGE_CYCLE_LENGTH_OVERRIDE_DAYS] }
    val averagePeriodLengthOverrideDays: Flow<Int?> = store.data.map { it[Keys.AVERAGE_PERIOD_LENGTH_OVERRIDE_DAYS] }

    suspend fun setAverageCycleLengthOverrideDays(days: Int?) {
        store.edit { if (days != null) it[Keys.AVERAGE_CYCLE_LENGTH_OVERRIDE_DAYS] = days else it.remove(Keys.AVERAGE_CYCLE_LENGTH_OVERRIDE_DAYS) }
    }

    suspend fun setAveragePeriodLengthOverrideDays(days: Int?) {
        store.edit { if (days != null) it[Keys.AVERAGE_PERIOD_LENGTH_OVERRIDE_DAYS] = days else it.remove(Keys.AVERAGE_PERIOD_LENGTH_OVERRIDE_DAYS) }
    }
}
