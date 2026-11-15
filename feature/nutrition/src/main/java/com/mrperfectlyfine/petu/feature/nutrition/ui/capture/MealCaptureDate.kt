package com.mrperfectlyfine.petu.feature.nutrition.ui.capture

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/** Retain the selected calendar day while assigning the submission's local time. */
internal fun mealCaptureTimestamp(
    selectedDateEpochDay: Long?,
    now: Long = System.currentTimeMillis(),
    zone: ZoneId = ZoneId.systemDefault(),
): Long {
    if (selectedDateEpochDay == null) return now
    return Instant.ofEpochMilli(now).atZone(zone)
        .with(LocalDate.ofEpochDay(selectedDateEpochDay))
        .toInstant().toEpochMilli()
}
