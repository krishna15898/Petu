package com.example.petu.feature.finance.data.model

/** Fixed v1 spend taxonomy - see docs/super-app/04-feature-specs/finance.md. */
enum class Category {
    FOOD_DELIVERY,
    RESTAURANTS,
    GROCERIES,
    RENT,
    SUBSCRIPTIONS,
    SHOPPING,
    CABS_TRANSPORT,
    FUEL,
    UTILITIES,
    ENTERTAINMENT,
    HEALTH,
    EDUCATION,
    PERSONAL_CARE,
    TRANSFERS,
    INVESTMENTS,
    FEES_CHARGES,
    INCOME,
    OTHER,
}

/** "CABS_TRANSPORT" -> "Cabs transport" for display. */
val Category.label: String
    get() = name.lowercase().replace('_', ' ').replaceFirstChar { it.uppercase() }


/** User-facing category name, including user-created categories. */
val Txn.categoryLabel: String
    get() = customCategory?.trim()?.takeIf { it.isNotEmpty() } ?: category.label

/** Built-in category matching by user-facing label, case-insensitive. */
fun builtInCategoryForLabel(label: String): Category? =
    Category.entries.firstOrNull { it.label.equals(label.trim(), ignoreCase = true) }

/** Stable cleanup for user-created category labels. */
fun normalizeCustomCategoryLabel(label: String): String =
    label.trim()
        .replace(Regex("\\s+"), " ")
        .take(48)
        .replaceFirstChar { if (it.isLowerCase()) it.titlecase() else it.toString() }
