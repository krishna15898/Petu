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
