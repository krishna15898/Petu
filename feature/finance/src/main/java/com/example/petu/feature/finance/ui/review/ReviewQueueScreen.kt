package com.example.petu.feature.finance.ui.review

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.example.petu.core.designsystem.components.PetuListDivider
import com.example.petu.core.designsystem.components.PetuOutlineCard
import com.example.petu.core.designsystem.components.PetuTopBar
import com.example.petu.core.designsystem.theme.PetuInkMuted
import com.example.petu.feature.finance.data.model.RawMessageRecord
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/**
 * Messages the deterministic parser couldn't turn into a transaction (see
 * IngestPipeline.PendingReview). "Create transaction" opens the regular blank editor
 * rather than a prefilled one - the raw text is shown right here for the user to read
 * off, which was judged a big enough win over typing from scratch without also
 * threading prefill data through FinanceTxnEditorRoute for this first slice.
 */
@Composable
fun ReviewQueueScreen(
    onNavigateBack: () -> Unit,
    onNavigateToNewTxn: () -> Unit,
    viewModel: ReviewQueueViewModel = hiltViewModel(),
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
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            PetuTopBar(title = "Review queue", onNavigateBack = onNavigateBack)

            if (uiState.items.isEmpty()) {
                Text(
                    text = "Nothing needs review right now.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = PetuInkMuted,
                )
            } else {
                PetuOutlineCard(
                    modifier = Modifier.fillMaxWidth(),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
                ) {
                    uiState.items.forEachIndexed { index, item ->
                        ReviewItemRow(
                            item = item,
                            onCreateTransaction = onNavigateToNewTxn,
                            onDismiss = { viewModel.onDismiss(item.id) },
                        )
                        if (index != uiState.items.lastIndex) PetuListDivider()
                    }
                }
            }
        }
    }
}

private val REVIEW_DATE_FORMAT: DateTimeFormatter = DateTimeFormatter.ofPattern("MMM d, h:mm a")

@Composable
private fun ReviewItemRow(item: RawMessageRecord, onCreateTransaction: () -> Unit, onDismiss: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Text(
            text = REVIEW_DATE_FORMAT.format(item.postedAt.atZone(ZoneId.systemDefault())),
            style = MaterialTheme.typography.labelSmall,
            color = PetuInkMuted,
        )
        Text(text = item.body, style = MaterialTheme.typography.bodyMedium)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            TextButton(onClick = onCreateTransaction) { Text("Create transaction") }
            TextButton(onClick = onDismiss) { Text("Not a transaction") }
        }
    }
}
