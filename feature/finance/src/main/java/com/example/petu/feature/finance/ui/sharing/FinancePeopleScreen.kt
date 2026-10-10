package com.example.petu.feature.finance.ui.sharing

import androidx.compose.runtime.Composable
import com.example.petu.core.sharing.ui.PeopleScreen

/** Preserves the existing Finance route and deep link. */
@Composable
fun FinancePeopleScreen(onNavigateBack: () -> Unit, onEditProfile: () -> Unit) {
    PeopleScreen(onNavigateBack, onEditProfile)
}
