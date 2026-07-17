package com.example.petu.ui.apps

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.unit.dp
import com.example.petu.core.designsystem.components.AddAppTile
import com.example.petu.core.designsystem.components.AppIconTile
import com.example.petu.core.designsystem.components.PetuBottomNavBar
import com.example.petu.core.designsystem.components.PetuNavTab
import com.example.petu.core.designsystem.theme.AppTints
import com.example.petu.core.designsystem.theme.InstrumentSerif

@Composable
fun AppsScreen(
    onNavigateToNutrition: () -> Unit,
    onNavigateToTodo: () -> Unit,
    onNavigateToNotes: () -> Unit,
    onNavigateToPeriod: () -> Unit,
    onNavigateToHome: () -> Unit,
    onNavigateToSettings: () -> Unit,
) {
    Scaffold(containerColor = MaterialTheme.colorScheme.background) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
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
                    label = "Finance",
                    glyph = "F",
                    containerColor = AppTints.Finance.container,
                    onContainerColor = AppTints.Finance.onContainer,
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
                AddAppTile()
            }

            Box(modifier = Modifier.weight(1f))

            PetuBottomNavBar(
                selected = PetuNavTab.Apps,
                onSelect = { tab ->
                    when (tab) {
                        PetuNavTab.Home -> onNavigateToHome()
                        PetuNavTab.Apps -> Unit
                        PetuNavTab.Settings -> onNavigateToSettings()
                    }
                },
            )
        }
    }
}
