package com.example.petu.feature.investments.data.model

import androidx.room.Entity
import androidx.room.PrimaryKey
import kotlinx.serialization.Serializable
import java.time.Instant
import java.time.LocalDate

/** A debt: loan, credit card, or EMI - the liability side of net worth (decision 1). */
@Serializable
@Entity(tableName = "liabilities")
data class Liability(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val type: LiabilityType,
    val name: String,
    /** A positive magnitude - always subtracted from assets, never stored signed. */
    val outstandingBalanceMinor: Long,
    val isArchived: Boolean = false,
    val note: String? = null,
    @Serializable(with = InstantSerializer::class) val lastUpdatedAt: Instant,
    val lastUpdateSource: ValueSource = ValueSource.MANUAL,
    val accountTail: String? = null,
    val originalPrincipalMinor: Long? = null,
    val interestRateBp: Int? = null,
    @Serializable(with = LocalDateSerializer::class) val dueDate: LocalDate? = null,
)
