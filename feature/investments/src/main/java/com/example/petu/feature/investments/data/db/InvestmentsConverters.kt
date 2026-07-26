package com.example.petu.feature.investments.data.db

import androidx.room.TypeConverter
import com.example.petu.feature.investments.data.model.CapturedMessageStatus
import com.example.petu.feature.investments.data.model.CompoundingFrequency
import com.example.petu.feature.investments.data.model.InstrumentType
import com.example.petu.feature.investments.data.model.LiabilityType
import com.example.petu.feature.investments.data.model.OwnerType
import com.example.petu.feature.investments.data.model.ValueSource
import java.time.Instant
import java.time.LocalDate

class InvestmentsConverters {
    @TypeConverter
    fun fromInstant(value: Instant?): Long? = value?.toEpochMilli()

    @TypeConverter
    fun toInstant(value: Long?): Instant? = value?.let(Instant::ofEpochMilli)

    /** ISO-8601 (e.g. "2026-07-26") - java.time.LocalDate has no Room-native support. */
    @TypeConverter
    fun fromLocalDate(value: LocalDate?): String? = value?.toString()

    @TypeConverter
    fun toLocalDate(value: String?): LocalDate? = value?.let(LocalDate::parse)

    @TypeConverter
    fun fromInstrumentType(value: InstrumentType): String = value.name

    @TypeConverter
    fun toInstrumentType(value: String): InstrumentType = InstrumentType.valueOf(value)

    @TypeConverter
    fun fromLiabilityType(value: LiabilityType): String = value.name

    @TypeConverter
    fun toLiabilityType(value: String): LiabilityType = LiabilityType.valueOf(value)

    @TypeConverter
    fun fromCompoundingFrequency(value: CompoundingFrequency?): String? = value?.name

    @TypeConverter
    fun toCompoundingFrequency(value: String?): CompoundingFrequency? = value?.let(CompoundingFrequency::valueOf)

    /** Nullable signature - OwnerType is used both non-null (ValuationSnapshot.ownerType) and nullable (CapturedMessageRecord.resultingOwnerType). */
    @TypeConverter
    fun fromOwnerType(value: OwnerType?): String? = value?.name

    @TypeConverter
    fun toOwnerType(value: String?): OwnerType? = value?.let(OwnerType::valueOf)

    @TypeConverter
    fun fromValueSource(value: ValueSource): String = value.name

    @TypeConverter
    fun toValueSource(value: String): ValueSource = ValueSource.valueOf(value)

    @TypeConverter
    fun fromCapturedMessageStatus(value: CapturedMessageStatus): String = value.name

    @TypeConverter
    fun toCapturedMessageStatus(value: String): CapturedMessageStatus = CapturedMessageStatus.valueOf(value)
}
