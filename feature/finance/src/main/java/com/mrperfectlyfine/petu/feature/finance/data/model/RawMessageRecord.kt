package com.mrperfectlyfine.petu.feature.finance.data.model

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import kotlinx.serialization.Serializable
import java.time.Instant

/**
 * A captured notification/SMS body, kept locally for audit/reparse. Selected online
 * analysis, explicit expense sharing and user-chosen backup exports may transmit
 * this content (see docs/super-app/04-feature-specs/finance.md).
 * [contentHash] (sha256 of sender + normalized body + day bucket) gives free dedup on
 * rescans via a unique index.
 */
@Serializable
@Entity(
    tableName = "raw_message_records",
    indices = [Index("contentHash", unique = true), Index("status")],
)
data class RawMessageRecord(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    val sourceId: String,
    val sender: String,
    /** Friendly app/source label captured at notification time (for example "SMS" or "Google Pay"). */
    val sourceLabel: String? = null,
    val body: String,
    @Serializable(with = InstantSerializer::class)
    val postedAt: Instant,
    val contentHash: String,
    val resultingTxnId: Long? = null,
    val status: RawMessageStatus = RawMessageStatus.PENDING_REVIEW,
)
