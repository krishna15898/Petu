package com.mrperfectlyfine.petu.feature.finance.ui.rules

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.mrperfectlyfine.petu.core.designsystem.components.PetuOutlineCard
import com.mrperfectlyfine.petu.core.designsystem.components.PetuOutlinedPillButton
import com.mrperfectlyfine.petu.core.designsystem.components.PetuRetryButton
import com.mrperfectlyfine.petu.core.designsystem.components.PetuTopBar
import com.mrperfectlyfine.petu.feature.finance.data.db.RuleMessageSource
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

@Composable
internal fun RuleMessagePickerScreen(
    state: RuleMessagePickerState,
    onBack: () -> Unit,
    onQuery: (String) -> Unit,
    onLoadMore: () -> Unit,
    onRetry: () -> Unit,
    onSelect: (RuleMessageSource) -> Unit,
    onBlank: () -> Unit,
) {
    BackHandler(onBack = onBack)
    val focus = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    val locale = LocalConfiguration.current.locales[0]
    val timeFormat = remember(locale) { DateTimeFormatter.ofPattern("MMM d, yyyy · h:mm a", locale) }
    val listState = rememberLazyListState()
    val lastVisible by remember { derivedStateOf { listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0 } }
    LaunchedEffect(lastVisible, state.messages.size, state.isLoading, state.hasMore, state.error, state.isSelecting) {
        if (state.messages.isNotEmpty() && state.hasMore && !state.isLoading && !state.isSelecting && state.error == null &&
            lastVisible >= listState.layoutInfo.totalItemsCount - 4) onLoadMore()
    }
    LaunchedEffect(state.query, state.selectionError) { listState.scrollToItem(0) }
    LazyColumn(Modifier.fillMaxSize().imePadding().padding(horizontal = 18.dp), state = listState,
        contentPadding = PaddingValues(top = 4.dp, bottom = 20.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        item { PetuTopBar("Choose a message", onNavigateBack = onBack) }
        item { Text("Choose a saved message to fill in your rule, then review it before saving. Scroll to see older messages.") }
        item {
            OutlinedTextField(state.query, onValueChange = onQuery, label = { Text("Search messages") },
                modifier = Modifier.fillMaxWidth(), singleLine = true, enabled = !state.isSelecting)
        }
        item { PetuOutlinedPillButton("Create blank rule", onClick = { focus.clearFocus(); keyboard?.hide(); onBlank() }, enabled = !state.isSelecting) }
        state.selectionError?.let { error -> item { Text(error, color = MaterialTheme.colorScheme.error) } }
        if (!state.isLoading && state.error == null && state.messages.isEmpty()) item {
            Text(if (state.query.isBlank()) "No saved messages yet. You can create a blank rule instead."
                else "No messages match your search.")
        }
        items(state.messages, key = { "${it.sourceKind}:${it.rowId}" }) { message ->
            PetuOutlineCard(Modifier.fillMaxWidth().clickable(enabled = !state.isSelecting) {
                focus.clearFocus(); keyboard?.hide(); onSelect(message)
            }) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(message.sourceLabel?.takeIf { it.isNotBlank() && it != message.sender }
                        ?: "Captured message", style = MaterialTheme.typography.titleSmall)
                    Text(timeFormat.format(
                        Instant.ofEpochMilli(message.postedAtEpochMs).atZone(ZoneId.systemDefault())),
                        style = MaterialTheme.typography.bodySmall)
                    Text(message.preview, maxLines = 4, overflow = TextOverflow.Ellipsis)
                }
            }
        }
        if (state.isLoading || state.isSelecting) item { CircularProgressIndicator(Modifier.size(24.dp)) }
        state.error?.let { error -> item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(error, color = MaterialTheme.colorScheme.error)
                PetuRetryButton(onClick = onRetry, contentDescription = "Retry loading messages")
            }
        } }
    }
}
