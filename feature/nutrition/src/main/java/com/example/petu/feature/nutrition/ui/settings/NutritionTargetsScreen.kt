package com.example.petu.feature.nutrition.ui.settings

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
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
    val savedTargets by viewModel.targets.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var localTargets by remember { mutableStateOf<Map<String, String>>(emptyMap()) }

    // This effect ensures that the local state of the form is populated
    // with the values from the database when the screen first loads.
    LaunchedEffect(savedTargets) {
        localTargets = savedTargets
    }

    LaunchedEffect(Unit) {
        viewModel.saveEvent.collect { message ->
            Toast.makeText(context, message, Toast.LENGTH_LONG).show()
            onNavigateBack()
        }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(horizontal = 18.dp)
                .padding(top = 4.dp, bottom = 8.dp),
        ) {
            PetuTopBar(title = "Nutrition Targets", onNavigateBack = onNavigateBack)

            Spacer(modifier = Modifier.height(8.dp))

            PetuOutlinedPillButton(
                text = "Set targets with AI",
                onClick = onNavigateToTargetSetting,
                modifier = Modifier.fillMaxWidth(),
            )

            Spacer(modifier = Modifier.height(12.dp))

            SectionLabel(text = "Or set manually", modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp))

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
                onClick = { viewModel.saveAllTargets(localTargets) },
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
        modifier = Modifier.fillMaxWidth().heightIn(min = 55.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = nutrientName,
            style = MaterialTheme.typography.bodyLarge,
            color = PetuInk,
            modifier = Modifier.weight(1f).padding(end = 8.dp),
        )
        BasicTextField(
            value = value,
            onValueChange = { raw ->
                if (raw.length <= 18 && raw.all { it.isDigit() || it == '.' }) onValueChange(raw)
            },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            textStyle = MaterialTheme.typography.bodyMedium.copy(
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.End,
            ),
            modifier = Modifier
                .width(92.dp)
                .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f), RoundedCornerShape(8.dp))
                .padding(horizontal = 8.dp, vertical = 8.dp),
        )
        Text(
            text = unit,
            style = MaterialTheme.typography.bodyMedium,
            color = PetuInkMuted,
            maxLines = 1,
            softWrap = false,
            modifier = Modifier.padding(start = 8.dp).widthIn(min = 44.dp, max = 52.dp),
        )
    }
}
