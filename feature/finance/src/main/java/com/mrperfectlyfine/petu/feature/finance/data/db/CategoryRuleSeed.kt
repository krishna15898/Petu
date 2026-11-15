package com.mrperfectlyfine.petu.feature.finance.data.db

import androidx.sqlite.db.SupportSQLiteDatabase
import com.mrperfectlyfine.petu.feature.finance.data.model.Category
import com.mrperfectlyfine.petu.feature.finance.data.model.CategorySource

/**
 * Default merchant -> category dictionary. Seeded once, either via [FinanceDatabase]'s
 * create callback (fresh install) or inside `MIGRATION_1_2` (existing install) - both
 * paths call [insertCategoryRuleSeed] so the row set never drifts between them. Rows
 * that already exist (e.g. a user already corrected one to CategorySource.USER before
 * this ran) are left alone via INSERT OR IGNORE.
 */
internal val categoryRuleSeed: List<Triple<String, Category, CategorySource>> = listOf(
    Triple("SWIGGY", Category.FOOD_DELIVERY, CategorySource.RULE),
    Triple("ZOMATO", Category.FOOD_DELIVERY, CategorySource.RULE),
    Triple("SWIGGY INSTAMART", Category.GROCERIES, CategorySource.RULE),
    Triple("UBER", Category.CABS_TRANSPORT, CategorySource.RULE),
    Triple("OLA", Category.CABS_TRANSPORT, CategorySource.RULE),
    Triple("RAPIDO", Category.CABS_TRANSPORT, CategorySource.RULE),
    Triple("IRCTC", Category.CABS_TRANSPORT, CategorySource.RULE),
    Triple("NETFLIX", Category.SUBSCRIPTIONS, CategorySource.RULE),
    Triple("SPOTIFY", Category.SUBSCRIPTIONS, CategorySource.RULE),
    Triple("HOTSTAR", Category.SUBSCRIPTIONS, CategorySource.RULE),
    Triple("PRIME VIDEO", Category.SUBSCRIPTIONS, CategorySource.RULE),
    Triple("AMAZON PRIME", Category.SUBSCRIPTIONS, CategorySource.RULE),
    Triple("YOUTUBE PREMIUM", Category.SUBSCRIPTIONS, CategorySource.RULE),
    Triple("BIGBASKET", Category.GROCERIES, CategorySource.RULE),
    Triple("BLINKIT", Category.GROCERIES, CategorySource.RULE),
    Triple("ZEPTO", Category.GROCERIES, CategorySource.RULE),
    Triple("DMART", Category.GROCERIES, CategorySource.RULE),
    Triple("AMAZON", Category.SHOPPING, CategorySource.RULE),
    Triple("FLIPKART", Category.SHOPPING, CategorySource.RULE),
    Triple("MYNTRA", Category.SHOPPING, CategorySource.RULE),
    Triple("AJIO", Category.SHOPPING, CategorySource.RULE),
    Triple("INDIAN OIL", Category.FUEL, CategorySource.RULE),
    Triple("HP PETROL", Category.FUEL, CategorySource.RULE),
    Triple("BHARAT PETROLEUM", Category.FUEL, CategorySource.RULE),
    Triple("APOLLO PHARMACY", Category.HEALTH, CategorySource.RULE),
    Triple("PRACTO", Category.HEALTH, CategorySource.RULE),
    Triple("PHARMEASY", Category.HEALTH, CategorySource.RULE),
    Triple("AIRTEL", Category.UTILITIES, CategorySource.RULE),
    Triple("AIRTEL BLACK", Category.UTILITIES, CategorySource.RULE),
    Triple("JIO", Category.UTILITIES, CategorySource.RULE),
    Triple("JIOFIBER", Category.UTILITIES, CategorySource.RULE),
    Triple("ACT FIBERNET", Category.UTILITIES, CategorySource.RULE),
    Triple("BSNL", Category.UTILITIES, CategorySource.RULE),
    Triple("VODAFONE IDEA", Category.UTILITIES, CategorySource.RULE),
    Triple("BESCOM", Category.UTILITIES, CategorySource.RULE),
    Triple("BWSSB", Category.UTILITIES, CategorySource.RULE),
    Triple("TATA POWER", Category.UTILITIES, CategorySource.RULE),
    Triple("BOOKMYSHOW", Category.ENTERTAINMENT, CategorySource.RULE),
)

/** Inserts [categoryRuleSeed], leaving any pre-existing row (e.g. a user's own correction) untouched. */
internal fun SupportSQLiteDatabase.insertCategoryRuleSeed() {
    categoryRuleSeed.forEach { (merchant, category, source) ->
        execSQL(
            "INSERT OR IGNORE INTO category_rules (merchantNormalized, category, source) VALUES (?, ?, ?)",
            arrayOf<Any>(merchant, category.name, source.name),
        )
    }
}
