package com.mrperfectlyfine.petu.feature.nutrition.ui.nutrition

/** Calories use a full bar for positive intake against an explicitly zero goal. */
internal fun calorieProgressFraction(
    consumed: Float,
    target: Float,
    hasPositiveIntake: Boolean = consumed > 0f,
): Float = when {
    !consumed.isFinite() || !target.isFinite() || target < 0f -> 0f
    target == 0f -> if (hasPositiveIntake) 1f else 0f
    else -> (consumed.coerceAtMost(target) / target).coerceIn(0f, 1f)
}
