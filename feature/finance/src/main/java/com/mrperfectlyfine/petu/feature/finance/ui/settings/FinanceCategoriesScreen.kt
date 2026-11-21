package com.mrperfectlyfine.petu.feature.finance.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.mrperfectlyfine.petu.core.designsystem.components.PetuActionButton
import com.mrperfectlyfine.petu.core.designsystem.components.PetuActionStyle
import com.mrperfectlyfine.petu.core.designsystem.components.PetuListDivider
import com.mrperfectlyfine.petu.core.designsystem.components.PetuListRow
import com.mrperfectlyfine.petu.core.designsystem.components.PetuTopBar
import com.mrperfectlyfine.petu.core.ui.mvi.CollectEffects
import com.mrperfectlyfine.petu.feature.finance.data.model.normalizeCustomCategoryLabel

@Composable
fun FinanceCategoriesScreen(
    onNavigateBack: () -> Unit,
    viewModel: FinanceCategoriesViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    var newName by rememberSaveable { mutableStateOf<String?>(null) }
    var removing by rememberSaveable { mutableStateOf<String?>(null) }
    val listState = rememberLazyListState()
    var addedName by rememberSaveable { mutableStateOf<String?>(null) }

    fun closeDialog() {
        newName = null
        removing = null
        viewModel.clearError()
    }

    CollectEffects(viewModel) {
        addedName = newName?.let(::normalizeCustomCategoryLabel)
        closeDialog()
    }
    LaunchedEffect(addedName, state.labels) {
        val name = addedName ?: return@LaunchedEffect
        val index = state.labels.orEmpty().indexOfFirst { it.equals(name, ignoreCase = true) }
        if (index >= 0) {
            listState.scrollToItem(index)
            addedName = null
        }
    }

    Column(Modifier.fillMaxSize().padding(horizontal = 18.dp).padding(top = 4.dp)) {
        PetuTopBar(title = "Spend categories", onNavigateBack = onNavigateBack)
        PetuActionButton(
            onClick = { newName = "" },
            enabled = state.labels != null,
            style = PetuActionStyle.Primary,
            modifier = Modifier.padding(vertical = 12.dp),
        ) { Text("Add category") }
        val labels = state.labels
        when {
            labels == null -> Text("Loading categories…")
            labels.isEmpty() -> Text("Add a category to use it when entering a spend.")
            else -> LazyColumn(state = listState, contentPadding = PaddingValues(bottom = 16.dp)) {
                itemsIndexed(labels, key = { _, label -> label }) { index, label ->
                    PetuListRow(title = label, trailing = {
                        IconButton(onClick = { removing = label }) {
                            Icon(Icons.Outlined.Delete, contentDescription = "Remove $label")
                        }
                    })
                    if (index < labels.lastIndex) PetuListDivider()
                }
            }
        }
    }

    if (newName != null || removing != null) {
        val add = newName != null
        val label = if (add) normalizeCustomCategoryLabel(newName.orEmpty()) else removing.orEmpty()
        val duplicate = add && state.labels.orEmpty().any { it.equals(label, ignoreCase = true) }
        AlertDialog(
            onDismissRequest = { if (!state.saving) closeDialog() },
            title = { Text(if (add) "Add category" else "Remove $label?") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (add) {
                        OutlinedTextField(
                            value = newName.orEmpty(),
                            onValueChange = { newName = it.take(48) },
                            enabled = !state.saving,
                            label = { Text("Category name") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                            isError = duplicate,
                        )
                        if (duplicate) Text("This category already exists.")
                    } else {
                        Text("This removes the category from the transaction picker. Saved transactions and rules keep their category.")
                    }
                    state.error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                }
            },
            confirmButton = {
                PetuActionButton(
                    onClick = { viewModel.setVisible(label, add) },
                    enabled = !state.saving && label.isNotBlank() && !duplicate,
                    style = if (add) PetuActionStyle.Primary else PetuActionStyle.Destructive,
                ) { Text(if (add) "Add" else "Remove") }
            },
            dismissButton = { PetuActionButton(onClick = ::closeDialog, enabled = !state.saving) { Text("Cancel") } },
        )
    }
}
