package com.example.petu.feature.investments.ui.editor

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.example.petu.core.designsystem.components.PetuTopBar
import com.example.petu.core.designsystem.components.SectionLabel
import com.example.petu.core.ui.mvi.CollectEffects
import com.example.petu.feature.investments.data.model.CompoundingFrequency
import com.example.petu.feature.investments.data.model.InstrumentType
import com.example.petu.feature.investments.data.model.label

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun InstrumentEditorScreen(
    instrumentId: Long?,
    onNavigateBack: () -> Unit,
    viewModel: InstrumentEditorViewModel = hiltViewModel(),
    prefillType: InstrumentType? = null,
    prefillIdentifier: String? = null,
    prefillAmountMinor: Long? = null,
    prefillCapturedMessageId: Long? = null,
) {
    val uiState by viewModel.state.collectAsStateWithLifecycle()

    LaunchedEffect(instrumentId) {
        viewModel.load(instrumentId, prefillType, prefillIdentifier, prefillAmountMinor, prefillCapturedMessageId)
    }

    CollectEffects(viewModel) { effect ->
        when (effect) {
            InstrumentEditorEffect.NavigateBack -> onNavigateBack()
        }
    }

    Scaffold(containerColor = MaterialTheme.colorScheme.background) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(padding)
                .padding(horizontal = 18.dp)
                .padding(top = 14.dp, bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            PetuTopBar(
                title = if (uiState.isEditingExisting) "Edit asset" else "New asset",
                onNavigateBack = onNavigateBack,
                actions = {
                    if (uiState.isEditingExisting) {
                        IconButton(onClick = viewModel::onDelete) {
                            Icon(Icons.Filled.Delete, contentDescription = "Delete asset", tint = MaterialTheme.colorScheme.error)
                        }
                    }
                },
            )

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SectionLabel(text = "Type")
                InstrumentTypeDropdown(selected = uiState.type, onSelected = viewModel::onTypeSelected)
            }

            OutlinedTextField(
                value = uiState.name,
                onValueChange = viewModel::onNameChanged,
                label = { Text("Name") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )

            OutlinedTextField(
                value = uiState.currentValueText,
                onValueChange = viewModel::onCurrentValueChanged,
                label = { Text("Current value (₹)") },
                singleLine = true,
                readOnly = uiState.type == InstrumentType.FD,
                supportingText = if (uiState.type == InstrumentType.FD) {
                    { Text("Recalculated daily from principal, rate, and compounding") }
                } else {
                    null
                },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                modifier = Modifier.fillMaxWidth(),
            )

            OutlinedTextField(
                value = uiState.totalInvestedText,
                onValueChange = viewModel::onTotalInvestedChanged,
                label = { Text("Total invested (₹)") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                modifier = Modifier.fillMaxWidth(),
            )

            when (uiState.type) {
                InstrumentType.BANK_BALANCE -> {
                    OutlinedTextField(
                        value = uiState.accountTail,
                        onValueChange = viewModel::onAccountTailChanged,
                        label = { Text("Account last digits") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }

                InstrumentType.FD -> {
                    OutlinedTextField(
                        value = uiState.principalText,
                        onValueChange = viewModel::onPrincipalChanged,
                        label = { Text("Principal (₹)") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = uiState.interestRateText,
                        onValueChange = viewModel::onInterestRateChanged,
                        label = { Text("Interest rate (% p.a.)") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        SectionLabel(text = "Compounding")
                        CompoundingDropdown(selected = uiState.compounding, onSelected = viewModel::onCompoundingSelected)
                    }
                    EditorDateField(label = "Start date", date = uiState.startDate, onDateSelected = { date -> date?.let(viewModel::onStartDateSelected) })
                    EditorDateField(label = "Maturity date", date = uiState.maturityDate, onDateSelected = viewModel::onMaturityDateSelected)
                }

                InstrumentType.MUTUAL_FUND, InstrumentType.STOCK -> {
                    OutlinedTextField(
                        value = uiState.identifier,
                        onValueChange = viewModel::onIdentifierChanged,
                        label = { Text(if (uiState.type == InstrumentType.STOCK) "Ticker" else "Scheme name") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }

            OutlinedTextField(
                value = uiState.note,
                onValueChange = viewModel::onNoteChanged,
                label = { Text("Note (optional)") },
                modifier = Modifier.fillMaxWidth(),
            )

            Button(
                onClick = viewModel::onSave,
                enabled = uiState.canSave,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(if (uiState.isEditingExisting) "Save" else "Add asset")
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun InstrumentTypeDropdown(selected: InstrumentType, onSelected: (InstrumentType) -> Unit) {
    var expanded by remember { mutableStateOf(false) }

    ExposedDropdownMenuBox(expanded = expanded, onExpandedChange = { expanded = it }, modifier = Modifier.fillMaxWidth()) {
        OutlinedTextField(
            value = selected.label,
            onValueChange = {},
            readOnly = true,
            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded) },
            modifier = Modifier.menuAnchor(MenuAnchorType.Companion.PrimaryEditable, true).fillMaxWidth(),
        )
        ExposedDropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            InstrumentType.entries.forEach { type ->
                DropdownMenuItem(
                    text = { Text(type.label) },
                    onClick = {
                        onSelected(type)
                        expanded = false
                    },
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CompoundingDropdown(selected: CompoundingFrequency, onSelected: (CompoundingFrequency) -> Unit) {
    var expanded by remember { mutableStateOf(false) }

    ExposedDropdownMenuBox(expanded = expanded, onExpandedChange = { expanded = it }, modifier = Modifier.fillMaxWidth()) {
        OutlinedTextField(
            value = selected.label,
            onValueChange = {},
            readOnly = true,
            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded) },
            modifier = Modifier.menuAnchor(MenuAnchorType.Companion.PrimaryEditable, true).fillMaxWidth(),
        )
        ExposedDropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            CompoundingFrequency.entries.forEach { frequency ->
                DropdownMenuItem(
                    text = { Text(frequency.label) },
                    onClick = {
                        onSelected(frequency)
                        expanded = false
                    },
                )
            }
        }
    }
}
