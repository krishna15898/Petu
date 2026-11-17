package com.mrperfectlyfine.petu.feature.finance.data.model

import androidx.room.Entity
import androidx.room.Ignore
import androidx.room.PrimaryKey
import androidx.room.TypeConverter
import androidx.room.TypeConverters
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.math.BigInteger

@Serializable
data class SettledShare(
    val groupId: String,
    val title: String,
    val occurredAtEpochMs: Long,
    val priorMinor: Long,
    val currentMinor: Long,
) {
    /** Positive means the friend owes this device's owner. */
    val difference: BigInteger get() = BigInteger.valueOf(currentMinor) - BigInteger.valueOf(priorMinor)
}

@Serializable
@Entity(tableName = "split_settlements")
@TypeConverters(SettledSharesConverter::class)
data class SplitSettlement(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val peerId: String,
    val peerName: String,
    val recordedAtEpochMs: Long,
    val shares: List<SettledShare>,
) {
    @get:Ignore
    val net: BigInteger get() = shares.fold(BigInteger.ZERO) { total, share -> total + share.difference }
}

class SettledSharesConverter {
    @TypeConverter
    fun encode(shares: List<SettledShare>): String = json.encodeToString(shares)

    @TypeConverter
    fun decode(raw: String): List<SettledShare> = json.decodeFromString(raw)

    private companion object {
        val json = Json { ignoreUnknownKeys = true }
    }
}
