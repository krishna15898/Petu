package com.example.petu.feature.period.ui.history

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.example.petu.core.designsystem.components.PetuListDivider
import com.example.petu.core.designsystem.components.PetuListRow
import com.example.petu.core.designsystem.components.PetuOutlineCard
import com.example.petu.core.designsystem.components.PetuTopBar
import com.example.petu.core.designsystem.theme.PetuInkMuted
import java.time.temporal.ChronoUnit

@Composable
fun PeriodHistoryScreen(
    onNavigateBack: () -> Unit,
    viewModel: PeriodHistoryViewModel = hiltViewModel(),
) {
    val uiState by viewModel.state.collectAsState()

    Scaffold(containerColor = MaterialTheme.colorScheme.background) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(horizontal = 18.dp)
                .padding(top = 14.dp, bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            PetuTopBar(title = "Cycle history", onNavigateBack = onNavigateBack)

            if (uiState.entries.isEmpty()) {
                Text(
                    text = "No cycles logged yet.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = PetuInkMuted,
                    modifier = Modifier.padding(top = 8.dp),
                )
            } else {
                PetuOutlineCard(modifier = Modifier.fillMaxWidth(), contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp)) {
                    uiState.entries.forEachIndexed { index, entry ->
                        val end = entry.endDate
                        PetuListRow(
                            title = "${entry.startDate} – ${end?.toString() ?: "ongoing"}",
                            subtitle = end?.let { "${ChronoUnit.DAYS.between(entry.startDate, it) + 1} days" },
                            trailing = {
                                IconButton(onClick = { viewModel.onDelete(entry.id) }) {
                                    Icon(Icons.Filled.Delete, contentDescription = "Delete cycle", tint = MaterialTheme.colorScheme.error)
                                }
                            },
                        )
                        if (index != uiState.entries.lastIndex) PetuListDivider()
                    }
                }
            }
        }
    }
}
