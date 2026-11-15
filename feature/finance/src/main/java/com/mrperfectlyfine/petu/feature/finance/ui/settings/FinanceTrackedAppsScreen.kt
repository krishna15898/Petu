package com.mrperfectlyfine.petu.feature.finance.ui.settings

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.mrperfectlyfine.petu.core.designsystem.components.*

@Composable
fun FinanceTrackedAppsScreen(
    onNavigateBack: () -> Unit,
    onAddApp: () -> Unit,
    picker: Boolean = false,
    viewModel: FinanceTrackedAppsViewModel = hiltViewModel(),
) {
    val patterns by viewModel.trackingPatterns.collectAsStateWithLifecycle(initialValue = emptyList())
    val choices by viewModel.choices.collectAsStateWithLifecycle()
    val search by viewModel.search.collectAsStateWithLifecycle()
    val selected by viewModel.selected.collectAsStateWithLifecycle()
    val lifecycle = LocalLifecycleOwner.current
    DisposableEffect(lifecycle) {
        val observer = LifecycleEventObserver { _, event -> if (event == Lifecycle.Event.ON_RESUME) viewModel.refresh() }
        lifecycle.lifecycle.addObserver(observer)
        onDispose { lifecycle.lifecycle.removeObserver(observer) }
    }
    val visible = choices.filter { (if (picker) !it.listed && it.app.installed else it.listed) &&
        (it.app.label.contains(search, true) || it.app.packageName.contains(search, true)) }
    Scaffold(contentWindowInsets = WindowInsets(0, 0, 0, 0), containerColor = MaterialTheme.colorScheme.background) { padding ->
        LazyColumn(Modifier.fillMaxSize().padding(padding).imePadding().padding(horizontal = 18.dp),
            contentPadding = PaddingValues(top = 4.dp, bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            item { PetuTopBar(if (picker) "Add tracked apps" else "Tracked apps", onNavigateBack) }
            item { Text(if (picker) "Choose apps whose notifications should be considered for automatic spend tracking."
                else "Recognised finance apps and your default SMS app start enabled. Other apps stay in captured history locally. Enabled apps and saved message formats control automatic spends. Online AI can receive transaction text.",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
            item { Text("Foreign-currency spends look up exchange rates online using only the currency pair and date, even with local AI. Amounts and notification text are not sent for conversion.",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
            if (!picker) item { PetuOutlinedPillButton(text = "Add another app", onClick = onAddApp) }
            item { OutlinedTextField(search, viewModel::search, label = { Text("Search apps") }, modifier = Modifier.fillMaxWidth(), singleLine = true) }
            if (visible.isEmpty()) item { Text(if (picker) "No more apps match. Apps that post notifications can also appear here."
                else "No tracked apps match.", style = MaterialTheme.typography.bodyMedium) }
            items(visible, key = { it.app.packageName }) { choice ->
                val checked = if (picker) choice.app.packageName in selected else choice.enabled
                PetuOutlineCard(Modifier.fillMaxWidth(), contentPadding = PaddingValues(0.dp)) {
                    Row(Modifier.fillMaxWidth().heightIn(min = 64.dp)
                        .toggleable(value = checked, role = Role.Checkbox,
                            onValueChange = { if (picker) viewModel.select(choice.app.packageName) else viewModel.setEnabled(choice.app, it) })
                        .padding(horizontal = 14.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(choice.app.label, style = MaterialTheme.typography.bodyLarge)
                            if (!choice.app.installed) Text("Not currently installed", style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Checkbox(checked, onCheckedChange = null)
                    }
                }
            }
            if (!picker && patterns.isNotEmpty()) {
                item { SectionLabel("Always-track formats") }
                items(patterns.filter { it.appLabel.contains(search, true) || it.format.contains(search, true) }, key = { "pattern." + it.id }) { pattern ->
                    PetuOutlineCard(Modifier.fillMaxWidth()) {
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(pattern.appLabel, style = MaterialTheme.typography.bodyLarge)
                                Text(pattern.format, maxLines = 3, overflow = TextOverflow.Ellipsis,
                                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            IconButton(onClick = { viewModel.removeTrackingPattern(pattern.id) }) {
                                Icon(Icons.Default.Delete, contentDescription = "Remove saved tracking format", tint = MaterialTheme.colorScheme.error)
                            }
                        }
                    }
                }
            }
            if (picker) item { PetuPillButton(text = "Add selected apps", onClick = { viewModel.addSelected(onNavigateBack) },
                enabled = selected.isNotEmpty(), modifier = Modifier.fillMaxWidth()) }
        }
    }
}
