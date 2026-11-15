package com.mrperfectlyfine.petu.feature.finance.ui.sharing

import androidx.compose.runtime.Composable
import com.mrperfectlyfine.petu.core.sharing.ui.PeopleScreen

/** Preserves the existing Finance route and deep link. */
@Composable
fun FinancePeopleScreen(onNavigateBack: () -> Unit, onEditProfile: () -> Unit) {
    PeopleScreen(onNavigateBack, onEditProfile)
}
