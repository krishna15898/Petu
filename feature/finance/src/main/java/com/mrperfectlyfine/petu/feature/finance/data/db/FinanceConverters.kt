package com.mrperfectlyfine.petu.feature.finance.data.db

import androidx.room.TypeConverter
import com.mrperfectlyfine.petu.feature.finance.data.model.AccountType
import com.mrperfectlyfine.petu.feature.finance.data.model.Category
import com.mrperfectlyfine.petu.feature.finance.data.model.CategorySource
import com.mrperfectlyfine.petu.feature.finance.data.model.Direction
import com.mrperfectlyfine.petu.feature.finance.data.model.RawMessageStatus
import com.mrperfectlyfine.petu.feature.finance.data.model.TxnSource
import java.time.Instant

class FinanceConverters {
    @TypeConverter
    fun fromInstant(value: Instant?): Long? = value?.toEpochMilli()

    @TypeConverter
    fun toInstant(value: Long?): Instant? = value?.let(Instant::ofEpochMilli)

    @TypeConverter
    fun fromAccountType(value: AccountType): String = value.name

    @TypeConverter
    fun toAccountType(value: String): AccountType = AccountType.valueOf(value)

    @TypeConverter
    fun fromDirection(value: Direction): String = value.name

    @TypeConverter
    fun toDirection(value: String): Direction = Direction.valueOf(value)

    @TypeConverter
    fun fromCategory(value: Category): String = value.name

    @TypeConverter
    fun toCategory(value: String): Category = Category.valueOf(value)

    @TypeConverter
    fun fromCategorySource(value: CategorySource): String = value.name

    @TypeConverter
    fun toCategorySource(value: String): CategorySource = CategorySource.valueOf(value)

    @TypeConverter
    fun fromTxnSource(value: TxnSource): String = value.name

    @TypeConverter
    fun toTxnSource(value: String): TxnSource = TxnSource.valueOf(value)

    @TypeConverter
    fun fromRawMessageStatus(value: RawMessageStatus): String = value.name

    @TypeConverter
    fun toRawMessageStatus(value: String): RawMessageStatus = RawMessageStatus.valueOf(value)
}
