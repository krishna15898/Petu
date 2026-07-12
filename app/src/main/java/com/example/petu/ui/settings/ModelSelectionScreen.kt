package com.example.petu.ui.settings

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.example.petu.core.ai.catalog.ModelCatalog
import com.example.petu.core.ai.catalog.ModelInfo
import com.example.petu.core.ai.provider.ProviderId

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ModelSelectionScreen(
    onNavigateBack: () -> Unit,
    viewModel: SettingsViewModel = hiltViewModel()
) {
    val selectedModelId by viewModel.selectedModelId.collectAsState(initial = null)

    Scaffold(topBar = { TopAppBar(
        title = { Text("AI Model Selection") },
        navigationIcon = {
            IconButton(onClick = onNavigateBack) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = "Go back"
                )
            }
        }
    ) }) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentPadding = PaddingValues(16.dp)
        ) {
            item {
                ModelSection(
                    title = "Online Models",
                    models = ModelCatalog.models.filter { it.provider != ProviderId.LOCAL },
                    selectedModelId = selectedModelId,
                    onModelSelected = viewModel::onModelSelected
                )
            }

            item { Spacer(modifier = Modifier.height(24.dp)) }

            item {
                ModelSection(
                    title = "Local Models (Offline)",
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
    Text(text = title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
    Spacer(modifier = Modifier.height(8.dp))

    Column {
        models.forEach { model ->
            ModelRow(
                modelInfo = model,
                isSelected = model.id == selectedModelId,
                onClick = { onModelSelected(model.id) }
            )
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
            .padding(vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        RadioButton(selected = isSelected, onClick = onClick)
        Spacer(modifier = Modifier.width(16.dp))
        Text(text = modelInfo.displayName, style = MaterialTheme.typography.bodyLarge)
    }
}
