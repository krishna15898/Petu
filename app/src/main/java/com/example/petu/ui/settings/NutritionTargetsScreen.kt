package com.example.petu.ui.settings

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Done

import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.example.petu.core.model.Nutrients

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NutritionTargetsScreen(
    onNavigateBack: () -> Unit,
    onNavigateToTargetSetting: () -> Unit,
    viewModel: NutritionTargetsViewModel = hiltViewModel()
) {
    val savedTargets by viewModel.targets.collectAsState()
    var localTargets by remember { mutableStateOf<Map<String, String>>(emptyMap()) }

    // This effect ensures that the local state of the form is populated
    // with the values from the database when the screen first loads.
    LaunchedEffect(savedTargets) {
        localTargets = savedTargets
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Daily Nutrition Targets") },
                navigationIcon = {
                    IconButton(onClick = onNavigateBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Go back")
                    }
                }
            )
        },
        floatingActionButton = {
            FloatingActionButton(onClick = {
                viewModel.saveAllTargets(localTargets)
                onNavigateBack() // Go back after saving
            }) {
                Icon(Icons.Default.Done, contentDescription = "Save Targets")
            }
        }
    ) { padding ->
        Column(modifier = Modifier.padding(padding)) {
            // AI Target Setting Section
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp)
            ) {
                OutlinedButton(
                    onClick = onNavigateToTargetSetting,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Set Daily Targets with AI")
                }
            }

            HorizontalDivider()

            // Manual Target Setting Section
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                item {
                    Text(
                        text = "Or set them manually:",
                        style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.padding(bottom = 8.dp)
                    )
                }
                items(Nutrients.allNutrients) { nutrientName ->
                    val unit = Nutrients.defaultUnits[nutrientName] ?: ""
                    val currentValue = localTargets[nutrientName] ?: ""

                    TargetInputRow(
                        nutrientName = nutrientName,
                        value = currentValue,
                        unit = unit,
                        onValueChange = { newValue ->
                            // Update the local map with the new value from the text field
                            localTargets = localTargets + (nutrientName to newValue)
                        }
                    )
                    HorizontalDivider()
                }
            }
        }
    }
}

@Composable
private fun TargetInputRow(
    nutrientName: String,
    value: String,
    unit: String,
    onValueChange: (String) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(text = nutrientName, modifier = Modifier.weight(1f))
        OutlinedTextField(
            value = value,
            onValueChange = onValueChange,
            modifier = Modifier
                .weight(0.8f)
                .padding(horizontal = 8.dp),
            placeholder = { Text("0") },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            singleLine = true,
            textStyle = LocalTextStyle.current.copy(textAlign = TextAlign.End)
        )
        Text(text = unit, modifier = Modifier.width(40.dp))
    }
}