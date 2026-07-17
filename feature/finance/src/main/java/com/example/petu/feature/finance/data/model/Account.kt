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
)
