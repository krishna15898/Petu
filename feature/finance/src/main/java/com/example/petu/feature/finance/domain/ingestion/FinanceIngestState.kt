package com.example.petu.feature.finance.domain.ingestion

import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import com.example.petu.core.datastore.DataStoreFactory
import kotlinx.coroutines.flow.first
import java.time.Instant
import javax.inject.Inject
import javax.inject.Singleton

private object Keys {
    val LAST_SCAN_AT_EPOCH_MILLI = longPreferencesKey("last_scan_at_epoch_milli")
}

/** Tracks the high-water mark [FinanceIngestWorker]'s periodic backfill scans have reached. */
@Singleton
class FinanceIngestState @Inject constructor(
    dataStoreFactory: DataStoreFactory,
) {
    private val store = dataStoreFactory.forFeature("finance")

    suspend fun lastScanAt(): Instant? =
        store.data.first()[Keys.LAST_SCAN_AT_EPOCH_MILLI]?.let(Instant::ofEpochMilli)

    suspend fun setLastScanAt(instant: Instant) {
        store.edit { it[Keys.LAST_SCAN_AT_EPOCH_MILLI] = instant.toEpochMilli() }
    }
}
