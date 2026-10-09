package com.example.petu.feature.period.ui.settings

import androidx.compose.foundation.layout.imePadding

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.example.petu.core.designsystem.components.PetuPillButton
import com.example.petu.core.designsystem.components.PetuTopBar
import com.example.petu.core.designsystem.components.SectionLabel
import com.example.petu.core.designsystem.components.PetuListRow
import com.example.petu.core.designsystem.theme.PetuInkMuted
import com.example.petu.feature.period.domain.model.CycleCalculator

@Composable
fun PeriodSettingsScreen(onNavigateBack: () -> Unit, onNavigateToPartner: () -> Unit = {}) {
    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize().imePadding()
                .verticalScroll(rememberScrollState())
                .padding(padding)
                .padding(horizontal = 18.dp)
                .padding(top = 4.dp, bottom = 16.dp),
        ) {
            PetuTopBar(title = "Period settings", onNavigateBack = onNavigateBack)
            Spacer(Modifier.height(18.dp))
            PeriodSettingsContent()
            Spacer(Modifier.height(18.dp))
            PetuListRow(title = "Partner sharing", subtitle = "Share Period history with one accepted partner", onClick = onNavigateToPartner)
        }
    }
}

@Composable
fun PeriodSettingsContent(viewModel: PeriodSettingsViewModel = hiltViewModel()) {
    val uiState by viewModel.state.collectAsStateWithLifecycle()
    Column(verticalArrangement = Arrangement.spacedBy(18.dp)) {
        OverrideField(
            label = "Average cycle length (days)",
            computedHint = uiState.computedCycleLengthDays?.let { "Computed from your history: $it days" }
                ?: "Not enough history yet - defaults to ${CycleCalculator.DEFAULT_CYCLE_LENGTH_DAYS} days",
            value = uiState.cycleLengthText,
            onValueChange = viewModel::onCycleLengthTextChanged,
            onSave = viewModel::onSaveCycleLength,
            canSave = uiState.canSaveCycleLength,
            error = uiState.cycleLengthError,
        )
        OverrideField(
            label = "Average period length (days)",
            computedHint = uiState.computedPeriodLengthDays?.let { "Computed from your history: $it days" }
                ?: "Not enough history yet",
            value = uiState.periodLengthText,
            onValueChange = viewModel::onPeriodLengthTextChanged,
            onSave = viewModel::onSavePeriodLength,
            canSave = uiState.canSavePeriodLength,
            error = uiState.periodLengthError,
        )
    }
}

@Composable
private fun OverrideField(
    label: String,
    computedHint: String,
    value: String,
    onValueChange: (String) -> Unit,
    onSave: () -> Unit,
    canSave: Boolean,
    error: String?,
) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        SectionLabel(text = label)
        Text(text = computedHint, style = MaterialTheme.typography.bodySmall, color = PetuInkMuted)
        Row(
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            OutlinedTextField(
                value = value,
                onValueChange = { text -> onValueChange(text.filter { it.isDigit() }) },
                placeholder = { Text("Days") },
                singleLine = true,
                isError = error != null,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                modifier = Modifier.weight(1f),
            )
            PetuPillButton(text = "Save", onClick = onSave, enabled = canSave)
        }
        error?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
    }
}
