package com.mrperfectlyfine.petu.ui.settings

import com.mrperfectlyfine.petu.core.designsystem.components.PetuActionButton
import com.mrperfectlyfine.petu.core.designsystem.components.PetuActionStyle

import android.widget.Toast
import android.text.format.Formatter
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.material.icons.filled.Timer
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.mrperfectlyfine.petu.core.ai.catalog.ModelCatalog
import com.mrperfectlyfine.petu.core.ai.catalog.ModelInfo
import com.mrperfectlyfine.petu.core.ai.settings.AiMiniApp
import androidx.compose.foundation.selection.toggleable
import com.mrperfectlyfine.petu.core.ai.provider.ProviderId
import com.mrperfectlyfine.petu.core.ai.provider.local.ModelDownloadState
import com.mrperfectlyfine.petu.core.designsystem.components.PetuListDivider
import com.mrperfectlyfine.petu.core.designsystem.components.PetuListRow
import com.mrperfectlyfine.petu.core.designsystem.components.PetuOutlineCard
import com.mrperfectlyfine.petu.core.designsystem.components.PetuSelectField
import com.mrperfectlyfine.petu.core.designsystem.components.PetuSelectOption
import com.mrperfectlyfine.petu.core.designsystem.components.PetuTopBar
import com.mrperfectlyfine.petu.core.designsystem.components.SectionLabel
import com.mrperfectlyfine.petu.core.designsystem.theme.PetuInkMuted

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ModelSelectionScreen(
    onNavigateBack: () -> Unit,
    viewModel: SettingsViewModel = hiltViewModel(),
) {
    val selection by viewModel.modelSelection.collectAsStateWithLifecycle(initialValue = null)
    val selectedMiniApp by viewModel.selectedMiniApp.collectAsStateWithLifecycle()
    val selectedModelId = selection?.modelIdFor(selectedMiniApp)
    val timings by viewModel.modelTimings.collectAsStateWithLifecycle(initialValue = emptyList())
    val freeStorage by viewModel.availableModelStorage.collectAsStateWithLifecycle()
    LifecycleResumeEffect(Unit) {
        viewModel.refreshModelStorage()
        onPauseOrDispose { }
    }
    var timingModelId by rememberSaveable { mutableStateOf<String?>(null) }
    ModelCatalog.find(timingModelId.orEmpty())?.let { model ->
        ModelRunTimesDialog(model, timings) { timingModelId = null }
    }
    val persistedModel = ModelCatalog.find(selectedModelId.orEmpty())
    val availableProviders = remember {
        providerDropdownChoices(ModelCatalog.models.map { it.provider })
    }
    var selectedProvider by remember(selectedModelId, selectedMiniApp, selection?.useSameModelForAll) {
        mutableStateOf(persistedModel?.provider?.takeUnless { it == ProviderId.CHATGPT } ?: ModelCatalog.default.provider)
    }
    val providerModels = ModelCatalog.offeredModels.filter { it.provider == selectedProvider }
    val selectedProviderModel = persistedModel?.takeIf { it.provider == selectedProvider }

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
            if (selectedModelId != null && persistedModel == null) item {
                Text("Your saved AI model is no longer available. Choose a provider and model to continue. Petu will keep your saved choice until you select another model.",
                    color = MaterialTheme.colorScheme.error)
            }
            if (persistedModel?.provider == ProviderId.CHATGPT) item {
                Text("ChatGPT account sign-in is no longer available. Choose a model to continue; API-key use is billed separately.",
                    color = MaterialTheme.colorScheme.error)
            }

            item {
                Text(
                    "Choose an AI model for each mini app, or use one for all. " +
                        "Online models receive the text or photos you analyze; local models run on this device.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = PetuInkMuted,
                )
            }

            item {
                Row(
                    modifier = Modifier.fillMaxWidth().toggleable(
                        value = selection?.useSameModelForAll ?: true,
                        enabled = selection != null,
                        role = Role.Switch,
                        onValueChange = viewModel::onUseSameModelForAllChanged,
                    ).padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("Use same model for all mini apps", modifier = Modifier.weight(1f))
                    Spacer(Modifier.width(12.dp))
                    Switch(checked = selection?.useSameModelForAll ?: true,
                        onCheckedChange = null, enabled = selection != null)
                }
            }
            if (selection?.useSameModelForAll == false) item {
                PetuSelectField("Mini app", selectedMiniApp.displayName, Modifier.fillMaxWidth()) { close ->
                    AiMiniApp.entries.forEach { app ->
                        PetuSelectOption(app.displayName, selected = app == selectedMiniApp,
                            onClick = { close(); viewModel.onMiniAppSelected(app) })
                    }
                }
            }

            if (selection?.useSameModelForAll == false && selectedMiniApp == AiMiniApp.PERIOD) item {
                Text("Period has no AI features yet.", style = MaterialTheme.typography.bodySmall, color = PetuInkMuted)
            }

            item {
                ProviderDropdown(
                    providers = availableProviders,
                    selected = selectedProvider,
                    onSelected = { selectedProvider = it },
                )
            }

            if (providerModels.isNotEmpty()) item {
                ModelDropdown(
                    models = providerModels,
                    selected = selectedProviderModel,
                    modelManager = viewModel.modelManager,
                    onSelected = { viewModel.onModelSelected(it.id) },
                )
            }

            if (selectedProvider == ProviderId.OPENAI) {
                item {
                    Text("Uses your OpenAI API key. API usage is billed separately from your ChatGPT plan.", color = PetuInkMuted)
                }
            }

            if (selectedProvider == ProviderId.LOCAL) {
                if (!viewModel.modelManager.isRuntimeCompatible) item {
                    Text("Incompatible with 32-bit devices. Local AI requires a 64-bit app and device. Choose an online model to use AI on this device.",
                        color = MaterialTheme.colorScheme.error)
                }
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

                freeStorage?.takeIf { available ->
                    val largest = providerModels.maxOfOrNull { (it.local?.sizeMb ?: 0).toLong() * 1_000_000 } ?: 0L
                    largest > 0 && available < largest * 2
                }?.let { available ->
                    item {
                        Text(
                            "Free storage on this device: ${Formatter.formatShortFileSize(LocalContext.current, available)}. " +
                                "Large model downloads may need more space.",
                            style = MaterialTheme.typography.bodySmall,
                            color = PetuInkMuted,
                            modifier = Modifier.padding(horizontal = 4.dp),
                        )
                    }
                }

                localModelGroups(providerModels).forEach { (label, models) ->
                    item { SectionLabel(label, Modifier.padding(horizontal = 4.dp)) }
                    item {
                        PetuOutlineCard(
                            modifier = Modifier.fillMaxWidth(),
                            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
                        ) {
                            models.forEachIndexed { index, model ->
                                val downloadState by viewModel.modelManager
                                    .downloadState(model.id)
                                    .collectAsStateWithLifecycle(initialValue = ModelDownloadState.NotDownloaded)
                                LocalModelRow(
                                    modelInfo = model,
                                    timingLabel = modelTimingLabel(model.id, timings),
                                    onShowTimings = { timingModelId = model.id },
                                    isSelected = model.id == selectedModelId,
                                    downloadState = downloadState,
                                    isCompatible = viewModel.modelManager.isRuntimeCompatible,
                                    onSelect = { viewModel.onModelSelected(model.id) },
                                    onDownload = { viewModel.downloadLocalModel(model.id) },
                                    onCancelDownload = { viewModel.cancelLocalModelDownload(model.id) },
                                    onDelete = { viewModel.deleteLocalModel(model.id) },
                                )
                                if (index != models.lastIndex) PetuListDivider()
                            }
                        }
                    }
                }

            } else {
                val measuredModels = providerModels.mapNotNull { model ->
                    modelTimingLabel(model.id, timings)?.let { model to it }
                }
                if (measuredModels.isNotEmpty()) item {
                    SectionLabel("Model run times", Modifier.padding(horizontal = 4.dp, vertical = 6.dp))
                    PetuOutlineCard(Modifier.fillMaxWidth(), contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp)) {
                        measuredModels.forEachIndexed { index, (model, label) ->
                            PetuListRow(title = model.displayName, subtitle = label,
                                onClick = { timingModelId = model.id },
                                trailing = { Icon(Icons.Filled.Timer, contentDescription = null) })
                            if (index != measuredModels.lastIndex) PetuListDivider()
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ProviderDropdown(providers: List<ProviderId>, selected: ProviderId, onSelected: (ProviderId) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        SectionLabel("Provider", Modifier.padding(horizontal = 4.dp))
        PetuSelectField("AI provider", providerDisplayName(selected), Modifier.fillMaxWidth()) { close ->
            providers.forEach { provider ->
                PetuSelectOption(providerDisplayName(provider), selected = provider == selected,
                    onClick = { close(); onSelected(provider) })
            }
        }
    }
}

@Composable
private fun ModelDropdown(
    models: List<ModelInfo>, selected: ModelInfo?,
    modelManager: com.mrperfectlyfine.petu.core.ai.provider.local.ModelManager, onSelected: (ModelInfo) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        SectionLabel("Model", Modifier.padding(horizontal = 4.dp))
        PetuSelectField("AI model", selected?.displayName ?: "Select a model", Modifier.fillMaxWidth()) { close ->
            models.forEach { model ->
                if (model.provider == ProviderId.LOCAL) {
                    val state by modelManager.downloadState(model.id).collectAsStateWithLifecycle(initialValue = ModelDownloadState.NotDownloaded)
                    PetuSelectOption(model.displayName, selected = model.id == selected?.id,
                        enabled = modelManager.isRuntimeCompatible && state == ModelDownloadState.Downloaded,
                        onClick = { close(); onSelected(model) })
                } else {
                    PetuSelectOption(model.displayName, selected = model.id == selected?.id,
                        onClick = { close(); onSelected(model) })
                }
            }
        }
    }
}

internal fun localModelGroups(models: List<ModelInfo>): List<Pair<String, List<ModelInfo>>> =
    listOf(true, false).mapNotNull { vision ->
        models.filter { it.supportsVision == vision }.sortedBy { it.displayName.lowercase() }.takeIf { it.isNotEmpty() }
            ?.let { (if (vision) "Text and picture" else "Text only") to it }
    }

internal fun modelCapabilityLabel(model: ModelInfo): String = if (model.supportsVision) "Text and image" else "Text only"

internal fun providerDropdownChoices(providers: List<ProviderId>): List<ProviderId> =
    providers.filterNot { it == ProviderId.CHATGPT }.distinct()

internal fun providerDisplayName(provider: ProviderId): String = when (provider) {
    ProviderId.GEMINI -> "Gemini"
    ProviderId.OPENAI, ProviderId.CHATGPT -> "ChatGPT"
    ProviderId.ANTHROPIC -> "Claude"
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
            listOfNotNull(if (state.isQueued) "Queued" else "Downloading ${state.progressPercent}%", size).joinToString(" · ")
        ModelDownloadState.Downloaded -> listOfNotNull("Downloaded", size).joinToString(" · ")
        is ModelDownloadState.Failed -> listOfNotNull("Download failed", size).joinToString(" · ")
    }
}

@Composable
private fun LocalModelRow(
    modelInfo: ModelInfo,
    timingLabel: String?,
    onShowTimings: () -> Unit,
    isSelected: Boolean,
    downloadState: ModelDownloadState,
    isCompatible: Boolean,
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

    val ready = isCompatible && downloadState == ModelDownloadState.Downloaded
    val progress = when (downloadState) {
        is ModelDownloadState.Downloading -> downloadState.progressPercent.coerceIn(0, 100) / 100f
        ModelDownloadState.Downloaded -> 1f
        else -> 0f
    }
    val colors = MaterialTheme.colorScheme
    val rightToLeft = LocalLayoutDirection.current == LayoutDirection.Rtl
    Box(
        modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp).clip(RoundedCornerShape(16.dp))
            .background(colors.primaryContainer.copy(alpha = 0.25f))
            .then(if (ready) Modifier.selectable(isSelected, role = Role.RadioButton, onClick = onSelect) else Modifier)
            .semantics {
                if (downloadState is ModelDownloadState.Downloading && !downloadState.isQueued)
                    progressBarRangeInfo = ProgressBarRangeInfo(progress, 0f..1f)
            },
    ) {
        Canvas(Modifier.matchParentSize()) {
            val width = size.width * progress
            drawRect(colors.primaryContainer, topLeft = androidx.compose.ui.geometry.Offset(
                if (rightToLeft) size.width - width else 0f, 0f), size = Size(width, size.height))
        }
        Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            RadioButton(selected = isSelected, onClick = null, enabled = ready)
            Spacer(Modifier.width(8.dp))
            Column(Modifier.weight(1f)) {
                Text(modelInfo.displayName, style = MaterialTheme.typography.bodyMedium, color = colors.onSurface)
                Text("${modelCapabilityLabel(modelInfo)} · ${localModelMenuSubtitle(modelInfo, downloadState)}",
                    style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
                if (!isCompatible) Text("Incompatible with 32-bit devices", style = MaterialTheme.typography.bodySmall,
                    color = colors.error)
                timingLabel?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant) }
                if (downloadState is ModelDownloadState.Failed) Text(downloadState.message,
                    style = MaterialTheme.typography.bodySmall, color = colors.error)
            }
            if (timingLabel != null) {
                IconButton(onClick = onShowTimings) {
                    Icon(Icons.Filled.Timer, "Run times: ${modelInfo.displayName}", tint = colors.primary)
                }
            }
            IconButton(enabled = isCompatible || downloadState is ModelDownloadState.Downloading || downloadState == ModelDownloadState.Downloaded, onClick = {
                when (downloadState) {
                    is ModelDownloadState.Downloading -> onCancelDownload()
                    ModelDownloadState.Downloaded -> showDeleteConfirm = true
                    else -> onDownload()
                }
            }) {
                val icon = when (downloadState) {
                    is ModelDownloadState.Downloading -> Icons.Filled.Close
                    ModelDownloadState.Downloaded -> Icons.Filled.Delete
                    is ModelDownloadState.Failed -> Icons.Filled.Refresh
                    else -> Icons.Filled.Download
                }
                val action = when (downloadState) {
                    is ModelDownloadState.Downloading -> "Cancel download"
                    ModelDownloadState.Downloaded -> "Delete model"
                    is ModelDownloadState.Failed -> "Retry download"
                    else -> "Download model"
                }
                Icon(icon, "$action: ${modelInfo.displayName}", tint = if (ready) colors.error else colors.primary)
            }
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
                PetuActionButton(
                    onClick = {
                        showDeleteConfirm = false
                        onDelete()
                    }, style = PetuActionStyle.Destructive) { Text("Delete") }
            },
            dismissButton = {
                PetuActionButton(onClick = { showDeleteConfirm = false }) { Text("Cancel") }
            },
        )
    }
}
