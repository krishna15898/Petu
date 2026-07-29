package com.example.petu.core.designsystem.theme

import androidx.compose.ui.graphics.Color

// Neutrals
val PetuCream = Color(0xFFFAF7F1)
val PetuCreamDeep = Color(0xFFEFEBE3)
val PetuCardOnCream = Color(0xFFFFFDF9)
val PetuInk = Color(0xFF2E2A33)
val PetuInkMuted = Color(0xFF8A8494)
val PetuHairline = Color(0x0F2E2A33) // rgba(46,42,51,.06)

// Bento dashboard background + chart bar track (design 1b)
val PetuBentoBackground = Color(0xFFF3EEE6)
val PetuBarTrack = Color(0xFFE9E2D5)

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

// Legacy Material dark scheme accents (kept for the dark theme variant)
val AppIconPurplePrimary = Color(0xffac49ff)
val AppIconPurpleSecondary = Color(0xFF9241d5)
val AppIconPurpleTertiary = Color(0xFFE8DAEF)
