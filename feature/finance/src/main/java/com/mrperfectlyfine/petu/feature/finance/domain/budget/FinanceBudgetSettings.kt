package com.mrperfectlyfine.petu.feature.finance.domain.budget

import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import com.mrperfectlyfine.petu.core.backup.AutoBackupScheduler
import com.mrperfectlyfine.petu.core.backup.BackupStateGate
import com.mrperfectlyfine.petu.core.datastore.DataStoreFactory
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

/** One repeating monthly INR limit; spend uses the same saved debit totals as Spends. */
@Singleton
class FinanceBudgetSettings @Inject constructor(
    factory: DataStoreFactory,
    private val backup: AutoBackupScheduler,
    private val gate: BackupStateGate,
) {
    private val store = factory.forFeature("finance_budget")
    private val limitKey = longPreferencesKey("monthly_limit_minor")
    val monthlyLimitMinor = store.data.map { it[limitKey] }

    suspend fun setMonthlyLimit(limit: Long?) = gate.withStableState {
        require(limit == null || limit > 0) { "Budget must be greater than zero." }
        store.edit { if (limit == null) it.remove(limitKey) else it[limitKey] = limit }
        backup.requestBackup()
    }
}

/** Legacy amount decoding remains covered while budget UI is deferred. */
internal fun parseBudgetMinor(text: String): Long? = runCatching {
    val value = text.trim()
    require(value.length in 1..24 && Regex("[0-9]+(?:\\.[0-9]{0,2})?").matches(value))
    java.math.BigDecimal(value).movePointRight(2).longValueExact().takeIf { it > 0 }
}.getOrNull()
