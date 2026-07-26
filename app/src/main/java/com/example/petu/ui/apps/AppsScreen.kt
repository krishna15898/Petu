package com.example.petu.ui.apps

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.unit.dp
import com.example.petu.core.designsystem.components.AddAppTile
import com.example.petu.core.designsystem.components.AppIconTile
import com.example.petu.core.designsystem.theme.AppTints
import com.example.petu.core.designsystem.theme.InstrumentSerif

@Composable
fun AppsScreen(
    onNavigateToNutrition: () -> Unit,
    onNavigateToTodo: () -> Unit,
    onNavigateToNotes: () -> Unit,
    onNavigateToPeriod: () -> Unit,
    onNavigateToFinance: () -> Unit,
    onNavigateToInvestments: () -> Unit,
) {
    Scaffold(containerColor = MaterialTheme.colorScheme.background) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(padding)
                .padding(horizontal = 20.dp)
                .padding(top = 14.dp, bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp),
        ) {
            Text(
                text = "Apps",
                fontFamily = InstrumentSerif,
                fontStyle = FontStyle.Italic,
                style = MaterialTheme.typography.headlineMedium,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                AppIconTile(
                    label = "Nutrition",
                    glyph = "N",
                    containerColor = AppTints.Nutrition.container,
                    onContainerColor = AppTints.Nutrition.onContainer,
                    onClick = onNavigateToNutrition,
                )
                AppIconTile(
                    label = "Spends",
                    glyph = "S",
                    containerColor = AppTints.Finance.container,
                    onContainerColor = AppTints.Finance.onContainer,
                    onClick = onNavigateToFinance,
                )
                AppIconTile(
                    label = "Todo",
                    glyph = "T",
                    containerColor = AppTints.Todo.container,
                    onContainerColor = AppTints.Todo.onContainer,
                    onClick = onNavigateToTodo,
                )
                AppIconTile(
                    label = "Notes",
                    glyph = "No",
                    containerColor = AppTints.Notes.container,
                    onContainerColor = AppTints.Notes.onContainer,
                    onClick = onNavigateToNotes,
                )
                AppIconTile(
                    label = "Period",
                    glyph = "P",
                    containerColor = AppTints.Period.container,
                    onContainerColor = AppTints.Period.onContainer,
                    onClick = onNavigateToPeriod,
                )
                AppIconTile(
                    label = "Net Worth",
                    glyph = "NW",
                    containerColor = AppTints.Investments.container,
                    onContainerColor = AppTints.Investments.onContainer,
                    onClick = onNavigateToInvestments,
                )
                AddAppTile()
            }
        }
    }
}
