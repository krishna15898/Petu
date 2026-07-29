package com.example.petu.core.designsystem.theme

import androidx.compose.ui.graphics.Color

/** A pastel container color + the text/icon color that reads on top of it. */
data class AppTint(val container: Color, val onContainer: Color, val accent: Color)

object AppTints {
    val Nutrition = AppTint(NutritionContainer, NutritionOnContainer, NutritionAccent)
    val Finance = AppTint(FinanceContainer, FinanceOnContainer, FinanceAccent)
    val Todo = AppTint(TodoContainer, TodoOnContainer, TodoAccent)
    val Notes = AppTint(NotesContainer, NotesOnContainer, NotesMuted)
    val Period = AppTint(PeriodContainer, PeriodOnContainer, PeriodAccent)
    val Investments = AppTint(InvestmentsContainer, InvestmentsOnContainer, InvestmentsAccent)
}
