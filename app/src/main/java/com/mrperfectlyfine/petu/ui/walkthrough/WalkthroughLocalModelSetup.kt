package com.mrperfectlyfine.petu.ui.walkthrough

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.mrperfectlyfine.petu.core.ai.catalog.ModelCatalog
import com.mrperfectlyfine.petu.core.ai.provider.local.ModelDownloadState
import com.mrperfectlyfine.petu.core.designsystem.components.PetuOutlineCard
import com.mrperfectlyfine.petu.core.designsystem.components.PetuPillButton
import com.mrperfectlyfine.petu.core.designsystem.components.PetuSelectField
import com.mrperfectlyfine.petu.core.designsystem.components.PetuSelectOption

private val localModels = ModelCatalog.offeredModels.filter { it.local != null }.sortedBy { it.local?.sizeMb }

@Composable
internal fun WalkthroughLocalModelSetup(state: WalkthroughState, viewModel: WalkthroughViewModel) {
    val manager = viewModel.modelManager
    PetuOutlineCard(Modifier.fillMaxWidth()) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Set up local AI", style = MaterialTheme.typography.titleMedium)
            if (!manager.isRuntimeCompatible) {
                Text("Local AI requires a 64-bit device and app. You can add an API key for an online model later in Settings.")
            } else {
                Text("Choose a model to analyze meals without an API key. The download continues while you finish the walkthrough. You can also set this up later in AI Model Settings.")
                val selectedModelId by viewModel.selectedModelId.collectAsStateWithLifecycle(initialValue = null)
                var pickedModelId by rememberSaveable { mutableStateOf<String?>(null) }
                val model = localModels.firstOrNull { it.id == (pickedModelId ?: selectedModelId) }
                    ?: localModels.first()
                val status by key(model.id) {
                    remember(manager) { manager.downloadState(model.id) }
                        .collectAsStateWithLifecycle(initialValue = null)
                }
                val selected = model.id == selectedModelId
                PetuSelectField(
                    "Local model",
                    model.displayName,
                    Modifier.fillMaxWidth(),
                    enabled = !state.choosingModel,
                ) { close ->
                    localModels.forEach { option ->
                        val inputs = if (option.supportsVision) "text and photos" else "text only"
                        PetuSelectOption(
                            "${option.displayName} · ${option.local?.sizeMb} MB · $inputs",
                            selected = option.id == model.id,
                            onClick = { close(); pickedModelId = option.id },
                        )
                    }
                }
                val downloading = status as? ModelDownloadState.Downloading
                when (val download = status) {
                    is ModelDownloadState.Downloading -> Text(
                        if (download.isQueued) "Download queued. You can continue."
                        else "Downloading · ${download.progressPercent}%. You can continue.",
                    )
                    is ModelDownloadState.Failed -> Text(download.message, color = MaterialTheme.colorScheme.error)
                    ModelDownloadState.Downloaded -> if (selected) Text("Ready to use.")
                    else -> Unit
                }
                if (!selected || (downloading == null && status != ModelDownloadState.Downloaded)) {
                    PetuPillButton(
                        text = when {
                            state.choosingModel -> "Setting up…"
                            status is ModelDownloadState.Failed -> "Retry download"
                            downloading != null || status == ModelDownloadState.Downloaded -> "Use this model"
                            else -> "Download and use · ${model.local?.sizeMb} MB"
                        },
                        enabled = status != null && selectedModelId != null && !state.choosingModel,
                        onClick = { viewModel.chooseLocalModel(model.id) },
                    )
                }
                state.modelError?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            }
        }
    }
}
