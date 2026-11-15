package com.mrperfectlyfine.petu.feature.period.ui.period

internal fun periodEstimateLabel(daysUntil: Long): String = when {
    daysUntil > 0 -> "Period expected in $daysUntil day${if (daysUntil == 1L) "" else "s"}"
    daysUntil == 0L -> "Period expected today"
    else -> "Period expected ${-daysUntil} day${if (daysUntil == -1L) "" else "s"} ago"
}
