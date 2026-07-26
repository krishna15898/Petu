package com.example.petu.feature.period.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.example.petu.core.designsystem.components.PetuPillButton
import com.example.petu.core.designsystem.components.PetuTopBar
import com.example.petu.core.designsystem.components.SectionLabel
import com.example.petu.core.designsystem.theme.PetuInkMuted
import com.example.petu.feature.period.domain.model.CycleCalculator

@Composable
fun PeriodSettingsScreen(
    onNavigateBack: () -> Unit,
    viewModel: PeriodSettingsViewModel = hiltViewModel(),
) {
    val uiState by viewModel.state.collectAsState()

    Scaffold(containerColor = MaterialTheme.colorScheme.background) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(padding)
                .padding(horizontal = 18.dp)
                .padding(top = 14.dp, bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(24.dp),
        ) {
            PetuTopBar(title = "Period settings", onNavigateBack = onNavigateBack)

            OverrideField(
                label = "Average cycle length (days)",
                computedHint = uiState.computedCycleLengthDays?.let { "Computed from your history: $it days" }
                    ?: "Not enough history yet - defaults to ${CycleCalculator.DEFAULT_CYCLE_LENGTH_DAYS} days",
                value = uiState.cycleLengthOverrideText,
                onValueChange = viewModel::onCycleLengthOverrideTextChanged,
                onSave = viewModel::onSaveCycleLengthOverride,
                onClear = viewModel::onClearCycleLengthOverride,
            )

            OverrideField(
                label = "Average period length (days)",
                computedHint = uiState.computedPeriodLengthDays?.let { "Computed from your history: $it days" }
                    ?: "Not enough history yet",
                value = uiState.periodLengthOverrideText,
                onValueChange = viewModel::onPeriodLengthOverrideTextChanged,
                onSave = viewModel::onSavePeriodLengthOverride,
                onClear = viewModel::onClearPeriodLengthOverride,
            )
        }
    }
}

@Composable
private fun OverrideField(
    label: String,
    computedHint: String,
    value: String,
    onValueChange: (String) -> Unit,
    onSave: () -> Unit,
    onClear: () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        SectionLabel(text = label)
        Text(text = computedHint, style = MaterialTheme.typography.bodySmall, color = PetuInkMuted)
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            OutlinedTextField(
                value = value,
                onValueChange = { text -> onValueChange(text.filter { it.isDigit() }) },
                placeholder = { Text("Override") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                modifier = Modifier.weight(1f),
            )
            PetuPillButton(text = "Save", onClick = onSave)
            if (value.isNotEmpty()) {
                TextButton(onClick = onClear) { Text("Clear") }
            }
        }
    }
}
