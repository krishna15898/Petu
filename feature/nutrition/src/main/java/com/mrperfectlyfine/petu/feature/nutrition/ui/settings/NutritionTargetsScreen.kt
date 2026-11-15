package com.mrperfectlyfine.petu.feature.nutrition.ui.settings

import android.widget.Toast
import android.content.res.Configuration
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.mrperfectlyfine.petu.core.designsystem.components.PetuListDivider
import com.mrperfectlyfine.petu.core.designsystem.components.PetuOutlineCard
import com.mrperfectlyfine.petu.core.designsystem.components.PetuOutlinedPillButton
import com.mrperfectlyfine.petu.core.designsystem.components.PetuEditableRow
import com.mrperfectlyfine.petu.core.designsystem.components.PetuPillButton
import com.mrperfectlyfine.petu.core.designsystem.components.PetuTopBar
import com.mrperfectlyfine.petu.core.designsystem.components.SectionLabel
import com.mrperfectlyfine.petu.feature.nutrition.domain.model.Nutrients
import com.mrperfectlyfine.petu.feature.nutrition.ui.analysis.parseNutrientAmount
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

@Composable
fun NutritionTargetsScreen(
    onNavigateBack: () -> Unit,
    onNavigateToTargetSetting: () -> Unit,
    viewModel: NutritionTargetsViewModel = hiltViewModel(),
    generatedTargetsJson: String? = null,
    onGeneratedTargetsApplied: () -> Unit = {}
) {
    val savedTargets by viewModel.targets.collectAsStateWithLifecycle()
    val saveError by viewModel.error.collectAsStateWithLifecycle()
    val calculation by viewModel.calculation.collectAsStateWithLifecycle(initialValue = null)
    val context = LocalContext.current
    val configuration = LocalConfiguration.current
    val pageScroll = configuration.orientation == Configuration.ORIENTATION_LANDSCAPE || configuration.fontScale >= 1.4f
    val pageScrollState = rememberScrollState()
    var draftJson by rememberSaveable { mutableStateOf("{}") }
    var sourceJson by rememberSaveable { mutableStateOf<String?>(null) }
    val localTargets = remember(draftJson) { Json.decodeFromString<Map<String, String>>(draftJson) }
    val hasInvalidTarget = localTargets.values.any { it.isNotBlank() && parseNutrientAmount(it) == null }

    // This effect ensures that the local state of the form is populated
    // with the values from the database when the screen first loads.
    LaunchedEffect(savedTargets) {
        savedTargets?.let { targets ->
            val savedJson = Json.encodeToString(targets)
            if (savedJson != sourceJson) {
                val previousSource = sourceJson?.let { Json.decodeFromString<Map<String, String>>(it) }
                draftJson = Json.encodeToString(mergeNutritionTargetsDraft(localTargets, previousSource, targets))
                sourceJson = savedJson
            }
        }
    }

    LaunchedEffect(generatedTargetsJson) {
        generatedTargetsJson?.let { returned ->
            val returnedTargets = Json.decodeFromString<Map<String, String>>(returned)
            draftJson = Json.encodeToString(applyReturnedTargetsDraft(localTargets, returnedTargets))
            onGeneratedTargetsApplied()
        }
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
                .fillMaxSize().imePadding()
                .then(if (pageScroll) Modifier.verticalScroll(pageScrollState) else Modifier)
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

            calculation?.let { job ->
                if (job.status in com.mrperfectlyfine.petu.feature.nutrition.domain.async.NutritionTargetJobs.ACTIVE) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                        Text("Calculating targets in the background…", style = MaterialTheme.typography.bodySmall)
                    }
                } else if (job.status == "FAILED") {
                    Text(job.error ?: "Couldn't calculate targets. Your current targets were kept.",
                        color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                    PetuOutlinedPillButton(text = "Retry target calculation", onClick = viewModel::retryCalculation)
                }
            }


            Spacer(modifier = Modifier.height(12.dp))

            SectionLabel(text = "Or set manually", modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp))
            Text(
                text = "Leave a target blank to reset your custom goal.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp),
            )

            PetuOutlineCard(
                modifier = Modifier.fillMaxWidth().then(if (pageScroll) Modifier else Modifier.weight(1f)),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
            ) {
                val targetRow: @Composable (String) -> Unit = { nutrientName ->
                    val unit = Nutrients.defaultUnits[nutrientName] ?: ""
                    val currentValue = localTargets[nutrientName] ?: ""

                    TargetInputRow(
                        nutrientName = nutrientName,
                        value = currentValue,
                        unit = unit,
                        editable = savedTargets != null,
                        onValueChange = { newValue ->
                            draftJson = Json.encodeToString(localTargets + (nutrientName to newValue))
                        },
                    )
                    if (nutrientName != Nutrients.allNutrients.last()) PetuListDivider()
                }
                if (pageScroll) {
                    Nutrients.allNutrients.forEach { targetRow(it) }
                } else {
                    LazyColumn(modifier = Modifier.fillMaxWidth().weight(1f)) {
                        items(Nutrients.allNutrients) { targetRow(it) }
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            if (hasInvalidTarget || saveError != null) {
                Text(
                    text = saveError ?: "Enter a valid, non-negative number for each target.",
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.padding(bottom = 8.dp),
                )
            }

            PetuPillButton(
                text = "Save targets",
                onClick = { viewModel.saveAllTargets(localTargets) },
                enabled = savedTargets != null && !hasInvalidTarget,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

@Composable
private fun TargetInputRow(nutrientName: String, value: String, unit: String, editable: Boolean, onValueChange: (String) -> Unit) {
    PetuEditableRow(label = "$nutrientName ($unit)", value = value, keyboardType = KeyboardType.Decimal,
        editable = editable,
        isError = value.isNotBlank() && parseNutrientAmount(value) == null,
        onValueChange = { raw -> if (raw.length <= 18 && raw.all { it.isDigit() || it == '.' }) onValueChange(raw) })
}
