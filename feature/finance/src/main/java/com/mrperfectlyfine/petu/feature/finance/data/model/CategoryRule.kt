package com.mrperfectlyfine.petu.feature.finance.data.model

import androidx.room.Entity
import androidx.room.PrimaryKey
import kotlinx.serialization.Serializable

/**
 * Merchant -> category dictionary used by the deterministic categorizer. [source]
 * tracks provenance so a [CategorySource.USER] correction is never overwritten by a
 * [CategorySource.RULE] reseed.
 */
@Serializable
@Entity(tableName = "category_rules")
data class CategoryRule(
    @PrimaryKey
    val merchantNormalized: String,
    val category: Category,
    val source: CategorySource,
)
