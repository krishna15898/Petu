package com.mrperfectlyfine.petu.feature.period.ui.settings

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.mrperfectlyfine.petu.core.designsystem.components.*
import com.mrperfectlyfine.petu.core.designsystem.theme.PetuInkMuted
import com.mrperfectlyfine.petu.feature.period.domain.model.CycleCalculator

@Composable
fun PeriodSettingsScreen(onNavigateBack: () -> Unit, onNavigateToPartner: () -> Unit) {
    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
    ) { padding ->
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState())
                .padding(padding).padding(horizontal = 18.dp)
                .padding(top = 4.dp, bottom = 16.dp),
        ) {
            PetuTopBar(title = "Period settings", onNavigateBack = onNavigateBack)
            Spacer(Modifier.height(18.dp))
            PeriodSettingsContent(onNavigateToPartner)
        }
    }
}

@Composable
fun PeriodSettingsContent(
    onNavigateToPartner: () -> Unit,
    viewModel: PeriodSettingsViewModel = hiltViewModel(),
) {
    val uiState by viewModel.state.collectAsStateWithLifecycle()
    var editingCycle by rememberSaveable { mutableStateOf<Boolean?>(null) }
    var draft by rememberSaveable { mutableStateOf("") }
    val saving = if (editingCycle == true) uiState.isSavingCycleLength else uiState.isSavingPeriodLength

    fun changeText(text: String) {
        draft = text
        if (editingCycle == true) viewModel.onCycleLengthTextChanged(text)
        else viewModel.onPeriodLengthTextChanged(text)
    }
    fun dismiss() {
        if (saving) return
        if (editingCycle == true) viewModel.onCycleLengthTextChanged(uiState.cycleLengthSavedText)
        else viewModel.onPeriodLengthTextChanged(uiState.periodLengthSavedText)
        editingCycle = null
    }
    LaunchedEffect(editingCycle, uiState.isLoaded) {
        if (editingCycle != null && uiState.isLoaded) changeText(draft)
    }
    LaunchedEffect(viewModel) {
        viewModel.effects.collect { effect ->
            if (editingCycle == effect.isCycle) editingCycle = null
        }
    }

    if (editingCycle != null && uiState.isLoaded) {
        val isCycle = editingCycle == true
        val computed = if (isCycle) uiState.computedCycleLengthDays else uiState.computedPeriodLengthDays
        val default = if (isCycle) CycleCalculator.DEFAULT_CYCLE_LENGTH_DAYS else CycleCalculator.DEFAULT_PERIOD_LENGTH_DAYS
        val error = if (isCycle) uiState.cycleLengthError else uiState.periodLengthError
        AlertDialog(
            onDismissRequest = ::dismiss,
            title = { Text(if (isCycle) "Average cycle length" else "Average period length") },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(
                        computed?.let { "Computed from your history: $it days" }
                            ?: "Not enough history yet - defaults to $default days",
                        style = MaterialTheme.typography.bodySmall,
                        color = PetuInkMuted,
                    )
                    OutlinedTextField(
                        value = draft,
                        onValueChange = { changeText(it.filter(Char::isDigit)) },
                        label = { Text("Days") },
                        singleLine = true,
                        enabled = !saving,
                        isError = error != null,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    )
                    error?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
                }
            },
            confirmButton = {
                PetuPillButton(
                    text = "Save",
                    enabled = if (isCycle) uiState.canSaveCycleLength else uiState.canSavePeriodLength,
                    onClick = {
                        if (isCycle) viewModel.onSaveCycleLength() else viewModel.onSavePeriodLength()
                    },
                )
            },
            dismissButton = { PetuOutlinedPillButton(text = "Cancel", onClick = ::dismiss, enabled = !saving) },
        )
    }

    PetuOutlineCard(
        modifier = Modifier.fillMaxWidth(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
    ) {
        PetuListRow(
            title = "Average cycle length",
            subtitle = if (uiState.isLoaded) "${uiState.cycleLengthSavedText} days" else "Loading…",
            onClick = if (uiState.isLoaded) ({
                draft = uiState.cycleLengthSavedText
                editingCycle = true
            }) else null,
            trailing = { Text("›", color = PetuInkMuted) },
        )
        PetuListDivider()
        PetuListRow(
            title = "Average period length",
            subtitle = if (uiState.isLoaded) "${uiState.periodLengthSavedText} days" else "Loading…",
            onClick = if (uiState.isLoaded) ({
                draft = uiState.periodLengthSavedText
                editingCycle = false
            }) else null,
            trailing = { Text("›", color = PetuInkMuted) },
        )
        PetuListDivider()
        PetuListRow(
            title = "Partner sharing",
            subtitle = "Share Period history with one accepted partner",
            onClick = onNavigateToPartner,
            trailing = { Text("›", color = PetuInkMuted) },
        )
    }
}
