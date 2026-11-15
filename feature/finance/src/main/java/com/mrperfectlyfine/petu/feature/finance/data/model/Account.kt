package com.mrperfectlyfine.petu.feature.finance.data.model

import androidx.room.Entity
import androidx.room.PrimaryKey
import kotlinx.serialization.Serializable
import java.time.Instant

@Serializable
@Entity(tableName = "accounts")
data class Account(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    val name: String,
    val type: AccountType,
    /**
     * Running balance in minor units (paise) - opportunistically overwritten from a
     * parsed "Avl Bal" figure. It is not user-editable in the UI; only meaningful when
     * [balanceSetAt] is non-null - an auto-created account with no balance-bearing
     * message yet defaults to 0 here, which is not a real balance, just an unset one.
     */
    val balanceMinor: Long = 0,
    /**
     * When [balanceMinor] was last actually confirmed (parsed or user-edited) - null means never, so the UI shows "unknown" rather than a fabricated ₹0.
     * No [ColumnInfo.defaultValue] here on purpose: MIGRATION_3_4 adds this column via a bare
     * `ALTER TABLE ... ADD COLUMN` with no DEFAULT clause, and an explicit `defaultValue = "NULL"`
     * doesn't reconcile against a genuinely-omitted default - Room's migration validation then
     * throws `Migration didn't properly handle: accounts(...)` on first launch. Leaving
     * defaultValue unspecified makes Room skip validating it, matching [Txn.rawMessageHash]'s
     * already-working precedent for the same bare-ALTER-TABLE-ADD-COLUMN shape.
     */
    @Serializable(with = InstantSerializer::class)
    val balanceSetAt: Instant? = null,
    val isArchived: Boolean = false,
    /** Last 3-4 digits as shown in bank SMS/notifications (e.g. "1234"), for matching a parsed message to this account. */
    val accountTail: String? = null,
)
