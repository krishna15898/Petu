package com.example.petu.ui.settings

import android.widget.Toast
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.example.petu.core.ai.catalog.ModelCatalog
import com.example.petu.core.ai.catalog.ModelInfo
import com.example.petu.core.ai.provider.ProviderId
import com.example.petu.core.ai.provider.local.ModelDownloadState
import com.example.petu.core.designsystem.components.PetuListDivider
import com.example.petu.core.designsystem.components.PetuOutlineCard
import com.example.petu.core.designsystem.components.PetuTopBar
import com.example.petu.core.designsystem.components.SectionLabel
import com.example.petu.core.designsystem.theme.PetuInk
import com.example.petu.core.designsystem.theme.PetuInkMuted

@Composable
fun ModelSelectionScreen(
    onNavigateBack: () -> Unit,
    viewModel: SettingsViewModel = hiltViewModel()
) {
    val selectedModelId by viewModel.selectedModelId.collectAsState(initial = null)

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(horizontal = 18.dp),
            contentPadding = PaddingValues(top = 14.dp, bottom = 8.dp),
        ) {
            item { PetuTopBar(title = "AI Models", onNavigateBack = onNavigateBack) }

            item { Spacer(modifier = Modifier.height(12.dp)) }

            item {
                ModelSection(
                    title = "Online models",
                    // Claude/Anthropic support stays wired in :core:ai (LlmProvider binding,
                    // routing) but is hidden from selection for now - see AiProviderModule.
                    models = ModelCatalog.models.filter { it.provider != ProviderId.LOCAL && it.provider != ProviderId.ANTHROPIC },
                    selectedModelId = selectedModelId,
                    onModelSelected = viewModel::onModelSelected
                )
            }

            item { Spacer(modifier = Modifier.height(20.dp)) }

            item {
                SectionLabel(text = "Local models (offline)", modifier = Modifier.padding(horizontal = 4.dp, vertical = 6.dp))
                PetuOutlineCard(modifier = Modifier.fillMaxWidth(), contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp)) {
                    val localModels = ModelCatalog.models.filter { it.provider == ProviderId.LOCAL }
                    localModels.forEachIndexed { index, model ->
                        val downloadState by viewModel.modelManager.downloadState(model.id).collectAsState(initial = ModelDownloadState.NotDownloaded)
                        LocalModelRow(
                            modelInfo = model,
                            isSelected = model.id == selectedModelId,
                            downloadState = downloadState,
                            onSelect = { viewModel.onModelSelected(model.id) },
                            onDownload = { viewModel.downloadLocalModel(model.id) },
                            onCancelDownload = { viewModel.cancelLocalModelDownload(model.id) },
                            onDelete = { viewModel.deleteLocalModel(model.id) },
                        )
                        if (index != localModels.lastIndex) PetuListDivider()
                    }
                }
            }
        }
    }
}

@Composable
private fun ModelSection(
    title: String,
    models: List<ModelInfo>,
    selectedModelId: String?,
    onModelSelected: (String) -> Unit
) {
    Column {
        SectionLabel(text = title, modifier = Modifier.padding(horizontal = 4.dp, vertical = 6.dp))
        PetuOutlineCard(modifier = Modifier.fillMaxWidth(), contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp)) {
            models.forEachIndexed { index, model ->
                ModelRow(
                    modelInfo = model,
                    isSelected = model.id == selectedModelId,
                    onClick = { onModelSelected(model.id) }
                )
                if (index != models.lastIndex) PetuListDivider()
            }
        }
    }
}

@Composable
private fun ModelRow(
    modelInfo: ModelInfo,
    isSelected: Boolean,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        RadioButton(selected = isSelected, onClick = onClick)
        Spacer(modifier = Modifier.width(12.dp))
        Text(text = modelInfo.displayName, style = MaterialTheme.typography.bodyLarge, color = PetuInk)
    }
}

/**
 * A local model can only be selected once it's downloaded - selecting it earlier
 * would just fail every request with LocalModelUnavailable (AiSettings/LlmRouter
 * don't block the selection itself, so the row-level affordance is what actually
 * prevents that footgun).
 */
@Composable
private fun LocalModelRow(
    modelInfo: ModelInfo,
    isSelected: Boolean,
    downloadState: ModelDownloadState,
    onSelect: () -> Unit,
    onDownload: () -> Unit,
    onCancelDownload: () -> Unit,
    onDelete: () -> Unit,
) {
    var showDeleteConfirm by remember { mutableStateOf(false) }
    var previousDownloadState by remember(modelInfo.id) { mutableStateOf<ModelDownloadState?>(null) }
    val context = LocalContext.current

    LaunchedEffect(downloadState) {
        val previous = previousDownloadState
        if (previous is ModelDownloadState.Downloading) {
            when (downloadState) {
                is ModelDownloadState.Downloaded ->
                    Toast.makeText(context, "${modelInfo.displayName} downloaded", Toast.LENGTH_LONG).show()
                is ModelDownloadState.Failed ->
                    Toast.makeText(context, "${modelInfo.displayName} download failed", Toast.LENGTH_LONG).show()
                else -> Unit
            }
        }
        previousDownloadState = downloadState
    }

    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RadioButton(selected = isSelected, onClick = onSelect, enabled = downloadState == ModelDownloadState.Downloaded)
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(text = modelInfo.displayName, style = MaterialTheme.typography.bodyLarge, color = PetuInk)
            val sizeMb = modelInfo.local?.sizeMb
            val subtitle = when (downloadState) {
                is ModelDownloadState.NotDownloaded -> if (sizeMb != null) "Not downloaded - $sizeMb MB" else "Not downloaded"
                is ModelDownloadState.Downloading -> "Downloading... ${downloadState.progressPercent}%"
                is ModelDownloadState.Downloaded -> "Downloaded"
                is ModelDownloadState.Failed -> downloadState.message
            }
            Text(text = subtitle, style = MaterialTheme.typography.bodySmall, color = PetuInkMuted)
        }
        Spacer(modifier = Modifier.width(8.dp))
        when (downloadState) {
            is ModelDownloadState.NotDownloaded, is ModelDownloadState.Failed ->
                TextButton(onClick = onDownload) { Text("Download") }
            is ModelDownloadState.Downloading ->
                TextButton(onClick = onCancelDownload) { Text("Cancel") }
            is ModelDownloadState.Downloaded ->
                TextButton(onClick = { showDeleteConfirm = true }) { Text("Delete") }
        }
    }

    if (showDeleteConfirm) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            title = { Text("Delete ${modelInfo.displayName}?") },
            text = { Text("You'll need to download it again (${modelInfo.local?.sizeMb ?: "?"} MB) to use local AI.") },
            confirmButton = {
                TextButton(onClick = {
                    showDeleteConfirm = false
                    onDelete()
                }) { Text("Delete") }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirm = false }) { Text("Cancel") }
            },
        )
    }
}
