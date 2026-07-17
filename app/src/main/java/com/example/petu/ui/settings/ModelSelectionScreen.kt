package com.example.petu.ui.settings

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.example.petu.core.ai.catalog.ModelCatalog
import com.example.petu.core.ai.catalog.ModelInfo
import com.example.petu.core.ai.provider.ProviderId
import com.example.petu.core.designsystem.components.PetuListDivider
import com.example.petu.core.designsystem.components.PetuOutlineCard
import com.example.petu.core.designsystem.components.PetuTopBar
import com.example.petu.core.designsystem.components.SectionLabel
import com.example.petu.core.designsystem.theme.PetuInk

@Composable
fun ModelSelectionScreen(
    onNavigateBack: () -> Unit,
    viewModel: SettingsViewModel = hiltViewModel()
) {
    val selectedModelId by viewModel.selectedModelId.collectAsState(initial = null)

    Scaffold(containerColor = MaterialTheme.colorScheme.background) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(horizontal = 18.dp),
            contentPadding = PaddingValues(top = 14.dp, bottom = 16.dp),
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
                ModelSection(
                    title = "Local models (offline)",
                    models = ModelCatalog.models.filter { it.provider == ProviderId.LOCAL },
                    selectedModelId = selectedModelId,
                    onModelSelected = viewModel::onModelSelected
                )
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
