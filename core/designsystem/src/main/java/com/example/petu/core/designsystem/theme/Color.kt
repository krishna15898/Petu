package com.example.petu.core.designsystem.theme

import androidx.compose.ui.graphics.Color

// Neutrals - a bright white base (was a dull cream/beige) with pastel tints layered on
// top via AppTints/AccentColor, per the "white with a light tint of pastels" direction.
val PetuCream = Color(0xFFFCFCFF)
val PetuCreamDeep = Color(0xFFF2EFFA)
val PetuCardOnCream = Color(0xFFFFFFFF)
val PetuInk = Color(0xFF2E2A33)
val PetuInkMuted = Color(0xFF8A8494)
val PetuHairline = Color(0x0F2E2A33) // rgba(46,42,51,.06)

// Bento dashboard background + chart bar track (design 1b)
val PetuBentoBackground = Color(0xFFFCFCFF)
val PetuBarTrack = Color(0xFFEDEAF5)

// Lavender accent (links, selection, todo)
val PetuLavender = Color(0xFFB7A6DC)
val PetuLavenderDeep = Color(0xFF5F5380)
val PetuLavenderContainer = Color(0xFFE5DDF4)

// Nutrition (pastel yellow)
val NutritionContainer = Color(0xFFF7ECC6)
val NutritionOnContainer = Color(0xFF77652B)
val NutritionAccent = Color(0xFFE2C55C)

// Finance (pastel blue)
val FinanceContainer = Color(0xFFD6E3F5)
val FinanceOnContainer = Color(0xFF3D5A85)
val FinanceAccent = Color(0xFF8FB3E3)

// Todo (pastel lilac) - shares the lavender accent above
val TodoContainer = PetuLavenderContainer
val TodoOnContainer = PetuLavenderDeep
val TodoAccent = PetuLavender

// Notes (beige)
val NotesContainer = Color(0xFFEDE3D2)
val NotesOnContainer = Color(0xFF6E624B)
val NotesMuted = PetuInkMuted

// Period (pastel rose)
val PeriodContainer = Color(0xFFF6DCE3)
val PeriodOnContainer = Color(0xFF8A4A5C)
val PeriodAccent = Color(0xFFE39FB3)

// Investments (pastel green) - deliberately a different green from Period's fertile-window
// dot color, distinct enough not to be confused even though both read as "green"
val InvestmentsContainer = Color(0xFFD9EAD3)
val InvestmentsOnContainer = Color(0xFF3F6B46)
val InvestmentsAccent = Color(0xFF7FB285)

// User-selectable accent palette (Settings > Theme, see AccentColor.kt) - a deep,
// readable-on-white tone plus its light pastel container, one pair per swatch.
val AccentSkyDeep = Color(0xFF3D6FA8)
val AccentSkyContainer = Color(0xFFDCEBFB)

val AccentRoseDeep = Color(0xFFA8506F)
val AccentRoseContainer = Color(0xFFFBE1EA)

val AccentAmberDeep = Color(0xFF8A6D1F)
val AccentAmberContainer = Color(0xFFFBEEC7)

val AccentSageDeep = Color(0xFF4C7A5D)
val AccentSageContainer = Color(0xFFDDEEE1)
