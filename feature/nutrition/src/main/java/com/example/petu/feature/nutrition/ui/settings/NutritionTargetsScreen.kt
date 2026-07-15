package com.example.petu.feature.nutrition.ui.settings

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.example.petu.core.designsystem.components.PetuListDivider
import com.example.petu.core.designsystem.components.PetuOutlineCard
import com.example.petu.core.designsystem.components.PetuOutlinedPillButton
import com.example.petu.core.designsystem.components.PetuPillButton
import com.example.petu.core.designsystem.components.PetuTopBar
import com.example.petu.core.designsystem.components.SectionLabel
import com.example.petu.core.designsystem.theme.PetuInk
import com.example.petu.core.designsystem.theme.PetuInkMuted
import com.example.petu.feature.nutrition.domain.model.Nutrients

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

    Scaffold(containerColor = MaterialTheme.colorScheme.background) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(horizontal = 18.dp)
                .padding(top = 14.dp, bottom = 16.dp),
        ) {
            PetuTopBar(title = "Nutrition Targets", onNavigateBack = onNavigateBack)

            Spacer(modifier = Modifier.height(12.dp))

            PetuOutlinedPillButton(
                text = "Set targets with AI",
                onClick = onNavigateToTargetSetting,
                modifier = Modifier.fillMaxWidth(),
            )

            Spacer(modifier = Modifier.height(20.dp))

            SectionLabel(text = "Or set manually", modifier = Modifier.padding(horizontal = 4.dp, vertical = 6.dp))

            PetuOutlineCard(
                modifier = Modifier.fillMaxWidth().weight(1f),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
            ) {
                LazyColumn(modifier = Modifier.fillMaxWidth().weight(1f)) {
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
                        if (nutrientName != Nutrients.allNutrients.last()) PetuListDivider()
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            PetuPillButton(
                text = "Save targets",
                onClick = {
                    viewModel.saveAllTargets(localTargets)
                    onNavigateBack()
                },
                modifier = Modifier.fillMaxWidth(),
            )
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
            .padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(text = nutrientName, style = MaterialTheme.typography.bodyLarge, color = PetuInk, modifier = Modifier.weight(1f))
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
        Text(text = unit, style = MaterialTheme.typography.bodySmall, color = PetuInkMuted, modifier = Modifier.width(40.dp))
    }
}
