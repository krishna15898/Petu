package com.example.petu.feature.investments.data.model

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import kotlinx.serialization.Serializable
import java.time.LocalDate

/**
 * One time-series table for both instruments and liabilities - feeds the historical
 * net-worth chart only. "Current net worth" itself is computed live off
 * [Instrument.currentValueMinor]/[Liability.outstandingBalanceMinor], never off this
 * table. The unique (ownerType, ownerId, date) index + REPLACE-on-insert collapses
 * multiple same-day updates into one row per day.
 */
@Serializable
@Entity(
    tableName = "valuation_snapshots",
    indices = [Index(value = ["ownerType", "ownerId", "date"], unique = true), Index("date")],
)
data class ValuationSnapshot(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val ownerType: OwnerType,
    val ownerId: Long,
    @Serializable(with = LocalDateSerializer::class) val date: LocalDate,
    val valueMinor: Long,
    val source: ValueSource,
)
