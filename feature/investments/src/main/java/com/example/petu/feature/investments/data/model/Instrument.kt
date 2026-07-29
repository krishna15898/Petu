package com.example.petu.feature.investments.data.model

import androidx.room.Entity
import androidx.room.PrimaryKey
import kotlinx.serialization.Serializable
import java.time.Instant
import java.time.LocalDate

/**
 * An asset: bank balance, FD, mutual fund, or stock (see [InstrumentType] for why v1
 * stops there). Single-table, enum-discriminated - not every column applies to every
 * type; "required for this type" is a ViewModel-level validation rule, not a DB one.
 */
@Serializable
@Entity(tableName = "instruments")
data class Instrument(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val type: InstrumentType,
    val name: String,
    val currentValueMinor: Long = 0,
    /** The one running total from decision 3 (no per-purchase ledger) - manually edited or bumped by ingestion. */
    val totalInvestedMinor: Long = 0,
    val isArchived: Boolean = false,
    val note: String? = null,
    @Serializable(with = InstantSerializer::class) val lastUpdatedAt: Instant,
    val lastUpdateSource: ValueSource = ValueSource.MANUAL,

    // BANK_BALANCE only - independent of Spends' own Account.accountTail (no cross-database link is possible, ADR-002/ADR-010)
    val accountTail: String? = null,

    // FD only
    val principalMinor: Long? = null,
    val interestRateBp: Int? = null,
    @Serializable(with = LocalDateSerializer::class) val startDate: LocalDate? = null,
    @Serializable(with = LocalDateSerializer::class) val maturityDate: LocalDate? = null,
    val compounding: CompoundingFrequency? = null,

    // MUTUAL_FUND / STOCK only
    val identifier: String? = null,
    val unitsMicro: Long? = null,
)
