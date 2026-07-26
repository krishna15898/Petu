package com.example.petu.feature.investments.ui.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Inbox
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.example.petu.core.designsystem.components.PetuListDivider
import com.example.petu.core.designsystem.components.PetuListRow
import com.example.petu.core.designsystem.components.PetuOutlineCard
import com.example.petu.core.designsystem.components.PetuTopBar
import com.example.petu.core.designsystem.components.SectionLabel
import com.example.petu.core.designsystem.theme.InstrumentSerif
import com.example.petu.core.designsystem.theme.PetuInkMuted
import com.example.petu.feature.investments.data.model.Instrument
import com.example.petu.feature.investments.data.model.Liability
import com.example.petu.feature.investments.data.model.label

@Composable
fun InvestmentsHomeScreen(
    onNavigateBack: () -> Unit,
    onNavigateToInstrumentEditor: (Long?) -> Unit,
    onNavigateToLiabilityEditor: (Long?) -> Unit,
    onNavigateToPendingMatches: () -> Unit,
    onNavigateToSources: () -> Unit,
    viewModel: InvestmentsHomeViewModel = hiltViewModel(),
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
            verticalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            PetuTopBar(
                title = "Net Worth",
                onNavigateBack = onNavigateBack,
                actions = {
                    IconButton(onClick = onNavigateToPendingMatches) {
                        Icon(Icons.Filled.Inbox, contentDescription = "Pending matches")
                    }
                    IconButton(onClick = onNavigateToSources) {
                        Icon(Icons.Filled.Settings, contentDescription = "Sources")
                    }
                },
            )

            PetuOutlineCard(modifier = Modifier.fillMaxWidth()) {
                SectionLabel(text = "Net worth")
                Text(
                    text = formatMinorAsRupees(uiState.netWorthMinor),
                    fontFamily = InstrumentSerif,
                    style = MaterialTheme.typography.headlineMedium,
                    modifier = Modifier.padding(top = 4.dp),
                )
                Row(
                    modifier = Modifier.fillMaxWidth().padding(top = 12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column {
                        Text(text = "Assets", style = MaterialTheme.typography.labelSmall, color = PetuInkMuted)
                        Text(text = formatMinorAsRupees(uiState.totalAssetsMinor), style = MaterialTheme.typography.bodyMedium)
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        Text(text = "Liabilities", style = MaterialTheme.typography.labelSmall, color = PetuInkMuted)
                        Text(text = formatMinorAsRupees(uiState.totalLiabilitiesMinor), style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    SectionLabel(text = "Assets")
                    TextButton(onClick = { onNavigateToInstrumentEditor(null) }) { Text("Add") }
                }
                if (uiState.instruments.isEmpty()) {
                    Text(
                        text = "No assets added yet.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = PetuInkMuted,
                    )
                } else {
                    PetuOutlineCard(modifier = Modifier.fillMaxWidth(), contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp)) {
                        uiState.instruments.forEachIndexed { index, instrument ->
                            InstrumentRow(instrument, onClick = { onNavigateToInstrumentEditor(instrument.id) })
                            if (index != uiState.instruments.lastIndex) PetuListDivider()
                        }
                    }
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    SectionLabel(text = "Liabilities")
                    TextButton(onClick = { onNavigateToLiabilityEditor(null) }) { Text("Add") }
                }
                if (uiState.liabilities.isEmpty()) {
                    Text(
                        text = "No liabilities added.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = PetuInkMuted,
                    )
                } else {
                    PetuOutlineCard(modifier = Modifier.fillMaxWidth(), contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp)) {
                        uiState.liabilities.forEachIndexed { index, liability ->
                            LiabilityRow(liability, onClick = { onNavigateToLiabilityEditor(liability.id) })
                            if (index != uiState.liabilities.lastIndex) PetuListDivider()
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun InstrumentRow(instrument: Instrument, onClick: () -> Unit) {
    PetuListRow(
        title = instrument.name,
        subtitle = instrument.type.label,
        onClick = onClick,
        trailing = { Text(text = formatMinorAsRupees(instrument.currentValueMinor), style = MaterialTheme.typography.bodyMedium) },
    )
}

@Composable
private fun LiabilityRow(liability: Liability, onClick: () -> Unit) {
    PetuListRow(
        title = liability.name,
        subtitle = liability.type.label,
        onClick = onClick,
        trailing = { Text(text = formatMinorAsRupees(liability.outstandingBalanceMinor), style = MaterialTheme.typography.bodyMedium) },
    )
}
