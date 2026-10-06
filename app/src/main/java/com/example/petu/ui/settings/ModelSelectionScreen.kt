package com.example.petu.ui.settings

import android.widget.Toast
import androidx.compose.foundation.Canvas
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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ModelSelectionScreen(
    onNavigateBack: () -> Unit,
    viewModel: SettingsViewModel = hiltViewModel(),
) {
    val selectedModelId by viewModel.selectedModelId.collectAsState(initial = null)
    val persistedModel = ModelCatalog.find(selectedModelId.orEmpty())
    val availableProviders = remember {
        ModelCatalog.models.map { it.provider }.distinct()
    }
    var selectedProvider by remember(selectedModelId) {
        mutableStateOf(persistedModel?.provider ?: ModelCatalog.default.provider)
    }
    val providerModels = ModelCatalog.models.filter { it.provider == selectedProvider }
    val selectedProviderModel = providerModels.firstOrNull { it.id == selectedModelId }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(horizontal = 18.dp),
            contentPadding = PaddingValues(top = 14.dp, bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            item { PetuTopBar(title = "AI Models", onNavigateBack = onNavigateBack) }

            item {
                Text(
                    "Choose a provider and model for AI across all mini-apps. " +
                        "Online models receive the text or photos you analyze; local models run on this device.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = PetuInkMuted,
                )
            }

            item {
                ProviderDropdown(
                    providers = availableProviders,
                    selected = selectedProvider,
                    onSelected = { selectedProvider = it },
                )
            }

            item {
                ModelDropdown(
                    models = providerModels,
                    selected = selectedProviderModel,
                    modelManager = viewModel.modelManager,
                    onSelected = { viewModel.onModelSelected(it.id) },
                )
            }

            if (selectedProvider == ProviderId.ANTHROPIC) {
                item {
                    Text(
                        "Anthropic models require an Anthropic API key in Settings → AI Provider Keys.",
                        style = MaterialTheme.typography.bodySmall,
                        color = PetuInkMuted,
                    )
                }
            }

            if (selectedProvider == ProviderId.LOCAL) {
                item {
                    Spacer(modifier = Modifier.height(2.dp))
                    SectionLabel(
                        text = "Local model downloads",
                        modifier = Modifier.padding(horizontal = 4.dp, vertical = 6.dp),
                    )
                    Text(
                        "Download a model before selecting it. Downloads are resumable, verified, and show live progress.",
                        style = MaterialTheme.typography.bodySmall,
                        color = PetuInkMuted,
                        modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp),
                    )
                }

                item {
                    PetuOutlineCard(
                        modifier = Modifier.fillMaxWidth(),
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
                    ) {
                        providerModels.forEachIndexed { index, model ->
                            val downloadState by viewModel.modelManager
                                .downloadState(model.id)
                                .collectAsState(initial = ModelDownloadState.NotDownloaded)
                            LocalModelRow(
                                modelInfo = model,
                                isSelected = model.id == selectedModelId,
                                downloadState = downloadState,
                                onSelect = { viewModel.onModelSelected(model.id) },
                                onDownload = { viewModel.downloadLocalModel(model.id) },
                                onCancelDownload = { viewModel.cancelLocalModelDownload(model.id) },
                                onDelete = { viewModel.deleteLocalModel(model.id) },
                            )
                            if (index != providerModels.lastIndex) PetuListDivider()
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ProviderDropdown(
    providers: List<ProviderId>,
    selected: ProviderId,
    onSelected: (ProviderId) -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }

    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        SectionLabel(text = "Provider", modifier = Modifier.padding(horizontal = 4.dp))
        ExposedDropdownMenuBox(
            expanded = expanded,
            onExpandedChange = { expanded = !expanded },
        ) {
            OutlinedTextField(
                value = providerDisplayName(selected),
                onValueChange = {},
                readOnly = true,
                singleLine = true,
                label = { Text("AI provider") },
                trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded) },
                modifier = Modifier
                    .menuAnchor(MenuAnchorType.PrimaryNotEditable)
                    .fillMaxWidth(),
            )
            ExposedDropdownMenu(
                expanded = expanded,
                onDismissRequest = { expanded = false },
            ) {
                providers.forEach { provider ->
                    DropdownMenuItem(
                        text = { Text(providerDisplayName(provider)) },
                        onClick = {
                            expanded = false
                            onSelected(provider)
                        },
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ModelDropdown(
    models: List<ModelInfo>,
    selected: ModelInfo?,
    modelManager: com.example.petu.core.ai.provider.local.ModelManager,
    onSelected: (ModelInfo) -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }

    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        SectionLabel(text = "Model", modifier = Modifier.padding(horizontal = 4.dp))
        ExposedDropdownMenuBox(
            expanded = expanded,
            onExpandedChange = { expanded = !expanded },
        ) {
            OutlinedTextField(
                value = selected?.displayName ?: "Select a model",
                onValueChange = {},
                readOnly = true,
                singleLine = true,
                label = { Text("AI model") },
                trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded) },
                modifier = Modifier
                    .menuAnchor(MenuAnchorType.PrimaryNotEditable)
                    .fillMaxWidth(),
            )
            ExposedDropdownMenu(
                expanded = expanded,
                onDismissRequest = { expanded = false },
            ) {
                models.forEach { model ->
                    if (model.provider == ProviderId.LOCAL) {
                        val state by modelManager
                            .downloadState(model.id)
                            .collectAsState(initial = ModelDownloadState.NotDownloaded)
                        val ready = state == ModelDownloadState.Downloaded
                        DropdownMenuItem(
                            text = {
                                Column {
                                    Text(model.displayName)
                                    if (!ready) {
                                        Text(
                                            localModelMenuSubtitle(model, state),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = PetuInkMuted,
                                        )
                                    }
                                }
                            },
                            enabled = ready,
                            onClick = {
                                expanded = false
                                onSelected(model)
                            },
                        )
                    } else {
                        DropdownMenuItem(
                            text = { Text(model.displayName) },
                            onClick = {
                                expanded = false
                                onSelected(model)
                            },
                        )
                    }
                }
            }
        }
    }
}

private fun providerDisplayName(provider: ProviderId): String = when (provider) {
    ProviderId.GEMINI -> "Google Gemini"
    ProviderId.OPENAI -> "OpenAI"
    ProviderId.ANTHROPIC -> "Anthropic (Claude)"
    ProviderId.OPENAI_COMPAT -> "OpenAI-compatible"
    ProviderId.LOCAL -> "Local (on-device)"
}

private fun localModelMenuSubtitle(
    model: ModelInfo,
    state: ModelDownloadState,
): String {
    val size = model.local?.sizeMb?.let { "$it MB" }
    return when (state) {
        ModelDownloadState.NotDownloaded -> listOfNotNull("Download first", size).joinToString(" · ")
        is ModelDownloadState.Downloading ->
            listOfNotNull("Downloading ${state.progressPercent}%", size).joinToString(" · ")
        ModelDownloadState.Downloaded -> listOfNotNull("Downloaded", size).joinToString(" · ")
        is ModelDownloadState.Failed -> listOfNotNull("Download failed", size).joinToString(" · ")
    }
}

/**
 * A local model can only be selected once it's downloaded - selecting it earlier
 * would just fail every request with LocalModelUnavailable.
 */
@Composable
private fun DownloadPieProgress(progressPercent: Int) {
    val fill = MaterialTheme.colorScheme.primary
    val track = MaterialTheme.colorScheme.primaryContainer
    Canvas(modifier = Modifier.size(40.dp)) {
        drawCircle(color = track)
        drawArc(
            color = fill,
            startAngle = -90f,
            sweepAngle = 360f * (progressPercent.coerceIn(0, 100) / 100f),
            useCenter = true,
        )
    }
}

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
                ModelDownloadState.Downloaded ->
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
        if (downloadState is ModelDownloadState.Downloading) {
            DownloadPieProgress(downloadState.progressPercent)
        } else {
            RadioButton(
                selected = isSelected,
                onClick = onSelect,
                enabled = downloadState == ModelDownloadState.Downloaded,
            )
        }
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = modelInfo.displayName,
                style = MaterialTheme.typography.bodyLarge,
                color = PetuInk,
            )
            val sizeMb = modelInfo.local?.sizeMb
            val sizeText = sizeMb?.let { "$it MB" }
            val subtitle = when (downloadState) {
                ModelDownloadState.NotDownloaded ->
                    listOfNotNull("Not downloaded", sizeText).joinToString(" · ")
                is ModelDownloadState.Downloading ->
                    listOfNotNull("Downloading ${downloadState.progressPercent}%", sizeText).joinToString(" · ")
                ModelDownloadState.Downloaded ->
                    listOfNotNull("Downloaded", sizeText).joinToString(" · ")
                is ModelDownloadState.Failed ->
                    listOfNotNull(downloadState.message, sizeText).joinToString(" · ")
            }
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = if (downloadState is ModelDownloadState.Failed) {
                    MaterialTheme.colorScheme.error
                } else {
                    PetuInkMuted
                },
            )
        }
        Spacer(modifier = Modifier.width(8.dp))
        when (downloadState) {
            ModelDownloadState.NotDownloaded, is ModelDownloadState.Failed ->
                TextButton(onClick = onDownload) {
                    Text(if (downloadState is ModelDownloadState.Failed) "Retry" else "Download")
                }
            is ModelDownloadState.Downloading ->
                TextButton(onClick = onCancelDownload) { Text("Cancel") }
            ModelDownloadState.Downloaded ->
                TextButton(onClick = { showDeleteConfirm = true }) { Text("Delete") }
        }
    }

    if (showDeleteConfirm) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            title = { Text("Delete ${modelInfo.displayName}?") },
            text = {
                Text(
                    "You'll need to download it again (${modelInfo.local?.sizeMb ?: "?"} MB) to use local AI.",
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showDeleteConfirm = false
                        onDelete()
                    },
                ) { Text("Delete") }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirm = false }) { Text("Cancel") }
            },
        )
    }
}
