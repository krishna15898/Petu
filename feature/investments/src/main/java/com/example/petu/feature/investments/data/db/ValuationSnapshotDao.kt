package com.example.petu.feature.investments.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import com.example.petu.feature.investments.data.model.OwnerType
import com.example.petu.feature.investments.data.model.ValuationSnapshot
import kotlinx.coroutines.flow.Flow

@Dao
interface ValuationSnapshotDao {
    /** REPLACE relies on the unique (ownerType, ownerId, date) index to collapse same-day updates. */
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(snapshot: ValuationSnapshot)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(snapshots: List<ValuationSnapshot>)

    @Query("SELECT * FROM valuation_snapshots WHERE ownerType = :ownerType AND ownerId = :ownerId ORDER BY date ASC")
    fun getForOwner(ownerType: OwnerType, ownerId: Long): Flow<List<ValuationSnapshot>>

    /** Unfiltered - used by backup export. */
    @Query("SELECT * FROM valuation_snapshots")
    suspend fun getAllSnapshot(): List<ValuationSnapshot>

    @Query("DELETE FROM valuation_snapshots")
    suspend fun deleteAll()

    /** Used by backup import to restore a full snapshot. */
    @Transaction
    suspend fun replaceAll(snapshots: List<ValuationSnapshot>) {
        deleteAll()
        insertAll(snapshots)
    }
}
