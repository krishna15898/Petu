package com.example.petu.feature.finance.data.model

import androidx.room.Entity
import androidx.room.PrimaryKey
import kotlinx.serialization.Serializable

@Serializable
@Entity(tableName = "accounts")
data class Account(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    val name: String,
    val type: AccountType,
    /** User-maintained running balance, in minor units (paise). Drives the net-worth tile. */
    val balanceMinor: Long = 0,
    val isArchived: Boolean = false,
    /** Last 3-4 digits as shown in bank SMS/notifications (e.g. "1234"), for matching a parsed message to this account. */
    val accountTail: String? = null,
)
