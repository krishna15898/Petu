package com.mrperfectlyfine.petu.feature.period.ui.navigation

import kotlinx.serialization.Serializable
import java.time.LocalDate

@Serializable object PeriodHomeRoute

@Serializable object PeriodHistoryRoute

/** Epoch days preserve the selected calendar date without a time-zone conversion. */
@Serializable data class PeriodSymptomLogRoute(val dateEpochDay: Long? = null, val openEditor: Boolean = false) {
    internal fun initialDate(
        restoredDateEpochDay: Long? = null,
        today: LocalDate = LocalDate.now(),
    ): LocalDate = LocalDate.ofEpochDay(restoredDateEpochDay ?: dateEpochDay ?: today.toEpochDay())
}

@Serializable object PeriodSettingsRoute
@Serializable object PeriodPartnerRoute
