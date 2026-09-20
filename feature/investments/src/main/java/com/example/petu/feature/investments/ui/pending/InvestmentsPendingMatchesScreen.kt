package com.example.petu.feature.investments.ui.pending

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.example.petu.core.designsystem.components.PetuListDivider
import com.example.petu.core.designsystem.components.PetuListRow
import com.example.petu.core.designsystem.components.PetuOutlineCard
import com.example.petu.core.designsystem.components.PetuTopBar
import com.example.petu.core.designsystem.theme.PetuInkMuted
import com.example.petu.feature.investments.data.model.Instrument
import com.example.petu.feature.investments.ui.home.formatMinorAsRupees
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/**
 * Messages the pipeline couldn't confidently apply on its own - either the parser
 * found nothing at all, or it found a purchase confirmation with no confident
 * instrument match (see [InvestmentsPendingMatchesViewModel]). "Match existing" and
 * "Add as new" are only offered when a purchase was actually parsed - a totally
 * unparsed message has no type hint to build either action from, so only "Dismiss"
 * applies there, the same asymmetry finance's own review queue accepts for its
 * unparsed messages.
 */
@Composable
fun InvestmentsPendingMatchesScreen(
    onNavigateBack: () -> Unit,
    onNavigateToAddAsNew: (PendingMatchItem) -> Unit,
    viewModel: InvestmentsPendingMatchesViewModel = hiltViewModel(),
) {
    val uiState by viewModel.state.collectAsStateWithLifecycle()
    var matchingItem by remember { mutableStateOf<PendingMatchItem?>(null) }

    matchingItem?.let { item ->
        MatchExistingDialog(
            item = item,
            loadCandidates = { viewModel.candidateInstruments(item) },
            onMatched = { instrumentId ->
                viewModel.onMatchToExisting(item, instrumentId)
                matchingItem = null
            },
            onDismissRequest = { matchingItem = null },
        )
    }

    Scaffold(containerColor = MaterialTheme.colorScheme.background) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(padding)
                .padding(horizontal = 18.dp)
                .padding(top = 14.dp, bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            PetuTopBar(title = "Pending matches", onNavigateBack = onNavigateBack)

            if (uiState.items.isEmpty()) {
                Text(
                    text = "Nothing needs your attention right now.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = PetuInkMuted,
                )
            } else {
                PetuOutlineCard(
                    modifier = Modifier.fillMaxWidth(),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
                ) {
                    uiState.items.forEachIndexed { index, item ->
                        PendingMatchRow(
                            item = item,
                            onMatchExisting = { matchingItem = item },
                            onAddAsNew = { onNavigateToAddAsNew(item) },
                            onDismiss = { viewModel.onDismiss(item) },
                        )
                        if (index != uiState.items.lastIndex) PetuListDivider()
                    }
                }
            }
        }
    }
}

private val PENDING_DATE_FORMAT: DateTimeFormatter = DateTimeFormatter.ofPattern("MMM d, h:mm a")

@Composable
private fun PendingMatchRow(
    item: PendingMatchItem,
    onMatchExisting: () -> Unit,
    onAddAsNew: () -> Unit,
    onDismiss: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Text(
            text = PENDING_DATE_FORMAT.format(item.record.postedAt.atZone(ZoneId.systemDefault())),
            style = MaterialTheme.typography.labelSmall,
            color = PetuInkMuted,
        )
        Text(text = item.record.body, style = MaterialTheme.typography.bodyMedium)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (item.parsed != null) {
                TextButton(onClick = onMatchExisting) { Text("Match existing") }
                TextButton(onClick = onAddAsNew) { Text("Add as new") }
            }
            TextButton(onClick = onDismiss) { Text("Dismiss") }
        }
    }
}

@Composable
private fun MatchExistingDialog(
    item: PendingMatchItem,
    loadCandidates: suspend () -> List<Instrument>,
    onMatched: (Long) -> Unit,
    onDismissRequest: () -> Unit,
) {
    var candidates by remember { mutableStateOf<List<Instrument>?>(null) }
    LaunchedEffect(item) { candidates = loadCandidates() }

    AlertDialog(
        onDismissRequest = onDismissRequest,
        title = { Text("Match to an existing instrument") },
        text = {
            val loaded = candidates
            when {
                loaded == null -> Text("Loading…")
                loaded.isEmpty() -> Text("No existing instruments of this type yet - add it as new instead.")
                else -> Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    loaded.forEach { instrument ->
                        PetuListRow(
                            title = instrument.name,
                            subtitle = formatMinorAsRupees(instrument.currentValueMinor),
                            onClick = { onMatched(instrument.id) },
                        )
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onClick = onDismissRequest) { Text("Cancel") } },
    )
}
