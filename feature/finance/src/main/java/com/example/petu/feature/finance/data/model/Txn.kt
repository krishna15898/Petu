package com.example.petu.feature.finance.data.model

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import kotlinx.serialization.Serializable
import java.time.Instant

@Serializable
@Entity(
    tableName = "txns",
    indices = [Index("accountId"), Index("occurredAt"), Index("category")],
)
data class Txn(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    val accountId: Long? = null,
    val amountMinor: Long,
    val direction: Direction,
    val merchant: String,
    val category: Category,
    @Serializable(with = InstantSerializer::class)
    val occurredAt: Instant,
    val note: String? = null,
)
