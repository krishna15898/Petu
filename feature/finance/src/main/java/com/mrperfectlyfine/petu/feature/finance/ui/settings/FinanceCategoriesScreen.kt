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
import androidx.compose.material3.AlertDialog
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
import com.mrperfectlyfine.petu.core.designsystem.components.PetuEditDeleteActions
import com.mrperfectlyfine.petu.core.designsystem.components.PetuListDivider
import com.mrperfectlyfine.petu.core.designsystem.components.PetuListRow
import com.mrperfectlyfine.petu.core.designsystem.components.PetuTopBar
import com.mrperfectlyfine.petu.core.ui.mvi.CollectEffects
import com.mrperfectlyfine.petu.feature.finance.data.model.builtInCategoryForLabel
import com.mrperfectlyfine.petu.feature.finance.data.model.label
import com.mrperfectlyfine.petu.feature.finance.data.model.normalizeCustomCategoryLabel

@Composable
fun FinanceCategoriesScreen(
    onNavigateBack: () -> Unit,
    viewModel: FinanceCategoriesViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    var draftName by rememberSaveable { mutableStateOf<String?>(null) }
    var selectedLabel by rememberSaveable { mutableStateOf<String?>(null) }
    val listState = rememberLazyListState()
    var savedName by rememberSaveable { mutableStateOf<String?>(null) }

    fun closeDialog() {
        draftName = null
        selectedLabel = null
        viewModel.clearError()
    }

    CollectEffects(viewModel) {
        savedName = draftName?.let(::normalizeCustomCategoryLabel)
        closeDialog()
    }
    LaunchedEffect(savedName, state.labels) {
        val name = savedName ?: return@LaunchedEffect
        val index = state.labels.orEmpty().indexOfFirst { it.equals(name, ignoreCase = true) }
        if (index >= 0) {
            listState.scrollToItem(index)
            savedName = null
        }
    }

    Column(Modifier.fillMaxSize().padding(horizontal = 18.dp).padding(top = 4.dp)) {
        PetuTopBar(title = "Spend categories", onNavigateBack = onNavigateBack)
        PetuActionButton(
            onClick = { draftName = "" },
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
                        PetuEditDeleteActions(
                            itemName = label,
                            onEdit = { selectedLabel = label; draftName = label },
                            onDelete = { selectedLabel = label },
                            deleteDescription = "Remove $label",
                        )
                    })
                    if (index < labels.lastIndex) PetuListDivider()
                }
            }
        }
    }

    if (draftName != null || selectedLabel != null) {
        val original = selectedLabel
        val removing = draftName == null
        val normalized = normalizeCustomCategoryLabel(draftName.orEmpty())
        val name = builtInCategoryForLabel(normalized)?.label ?: normalized
        val duplicate = state.labels.orEmpty().any { it != original && it.equals(name, ignoreCase = true) }
        AlertDialog(
            onDismissRequest = { if (!state.saving) closeDialog() },
            title = {
                Text(when {
                    removing -> "Remove $original?"
                    original != null -> "Edit category"
                    else -> "Add category"
                })
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (!removing) {
                        OutlinedTextField(
                            value = draftName.orEmpty(),
                            onValueChange = { draftName = it.take(48) },
                            enabled = !state.saving,
                            label = { Text("Category name") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                            isError = duplicate,
                        )
                        if (duplicate) Text("This category already exists.", color = MaterialTheme.colorScheme.error)
                        if (original != null) {
                            Text("Saved transactions and rules keep their original category.")
                        }
                    } else {
                        Text("This removes the category from the transaction picker. Saved transactions and rules keep their category.")
                    }
                    state.error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                }
            },
            confirmButton = {
                PetuActionButton(
                    onClick = {
                        when {
                            removing -> viewModel.setVisible(checkNotNull(original), false)
                            original != null -> viewModel.rename(original, name)
                            else -> viewModel.setVisible(name, true)
                        }
                    },
                    enabled = !state.saving && (removing || (name.isNotBlank() && !duplicate && name != original)),
                    style = if (removing) PetuActionStyle.Destructive else PetuActionStyle.Primary,
                ) {
                    Text(when {
                        removing -> "Remove"
                        original != null -> "Save"
                        else -> "Add"
                    })
                }
            },
            dismissButton = { PetuActionButton(onClick = ::closeDialog, enabled = !state.saving) { Text("Cancel") } },
        )
    }
}
