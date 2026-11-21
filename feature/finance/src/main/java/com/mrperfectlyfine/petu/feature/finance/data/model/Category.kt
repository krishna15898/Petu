package com.mrperfectlyfine.petu.feature.finance.data.model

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

/** Four distinct categories by last use, unaffected by backdating a transaction. */
fun recentCategoryLabels(txns: List<Txn>, available: List<String>? = null): List<String> {
    val visible = available?.associateBy { it.lowercase(java.util.Locale.ROOT) }
    return txns.sortedWith(
        compareByDescending<Txn> {
            it.categoryUsedAtEpochMs ?: it.originalOccurredAtEpochMs ?: it.occurredAt.toEpochMilli()
        }.thenByDescending { it.id },
    )
        .mapNotNull { if (visible == null) it.categoryLabel else visible[it.categoryLabel.lowercase(java.util.Locale.ROOT)] }
        .distinctBy { it.lowercase(java.util.Locale.ROOT) }
        .take(4)
}

/** Preserve recent order while filtering; all remaining labels are alphabetical. */
fun orderedCategoryLabels(
    allLabels: List<String>,
    recentLabels: List<String>,
    query: String,
): List<String> {
    val all = allLabels.filter { it.isNotBlank() }.distinctBy { it.lowercase(java.util.Locale.ROOT) }
    val recent = recentLabels.mapNotNull { label -> all.firstOrNull { it.equals(label, ignoreCase = true) } }
        .distinctBy { it.lowercase(java.util.Locale.ROOT) }
        .take(4)
    val remainder = all.filterNot { label -> recent.any { it.equals(label, ignoreCase = true) } }
        .sortedBy { it.lowercase(java.util.Locale.ROOT) }
    return (recent + remainder).filter { it.contains(query.trim(), ignoreCase = true) }
}
