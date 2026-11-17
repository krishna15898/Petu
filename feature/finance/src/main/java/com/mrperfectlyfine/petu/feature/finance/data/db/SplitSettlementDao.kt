package com.mrperfectlyfine.petu.feature.finance.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import com.mrperfectlyfine.petu.feature.finance.data.model.SplitSettlement
import kotlinx.coroutines.flow.Flow

@Dao
interface SplitSettlementDao {
    @Query("SELECT * FROM split_settlements ORDER BY id DESC")
    fun observe(): Flow<List<SplitSettlement>>

    @Query("SELECT * FROM split_settlements ORDER BY id DESC")
    suspend fun snapshot(): List<SplitSettlement>

    @Query("SELECT * FROM split_settlements WHERE peerId = :peerId ORDER BY id DESC LIMIT 1")
    suspend fun latestFor(peerId: String): SplitSettlement?

    @Insert
    suspend fun insert(row: SplitSettlement)

    @Insert
    suspend fun insertAll(rows: List<SplitSettlement>)

    @Query("DELETE FROM split_settlements WHERE id = :id")
    suspend fun delete(id: Long)

    @Query("DELETE FROM split_settlements")
    suspend fun clear()
}
