package com.mrperfectlyfine.petu.feature.nutrition.ui.analysis

import android.widget.Toast
import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.mrperfectlyfine.petu.core.designsystem.components.PetuSelectField
import com.mrperfectlyfine.petu.core.designsystem.components.PetuSelectOption
import com.mrperfectlyfine.petu.core.designsystem.components.PetuPillButton
import com.mrperfectlyfine.petu.core.designsystem.components.PetuOutlinedPillButton
import com.mrperfectlyfine.petu.core.designsystem.components.PetuTopBar
import kotlinx.coroutines.flow.collectLatest

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TargetSettingScreen(
    onNavigateBack: () -> Unit,
    viewModel: TargetSettingViewModel = hiltViewModel(),
    onGeneratedTargets: (String) -> Unit = { onNavigateBack() }
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val scrollState = rememberScrollState()

    val notificationPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        // Work is already persisted; denying alerts never cancels calculation.
        onNavigateBack()
    }
    LaunchedEffect(Unit) {
        viewModel.navigationEvent.collectLatest { result ->
            Toast.makeText(context, result.message, Toast.LENGTH_LONG).show()
            if (result.targetsJson != null) onGeneratedTargets(result.targetsJson)
            else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
                notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
            } else onNavigateBack()
        }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
    ) { padding ->
        Box(modifier = Modifier.fillMaxSize().imePadding()) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(scrollState)
                    .padding(padding)
                    .padding(horizontal = 18.dp)
                    .padding(top = 4.dp, bottom = 8.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                PetuTopBar(title = "Set Targets with AI", onNavigateBack = onNavigateBack)

                if (uiState.isProfileLoading) {
                    Text("Loading your saved profile…", style = MaterialTheme.typography.bodyMedium)
                } else if (!uiState.profileLoaded) {
                    uiState.error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                    PetuOutlinedPillButton(text = "Retry", onClick = viewModel::retryProfileLoad)
                }

                OutlinedTextField(
                    value = uiState.weight,
                    onValueChange = viewModel::onWeightChange,
                    enabled = uiState.profileLoaded,
                    label = { Text("Weight (kg)") },
                    shape = RoundedCornerShape(16.dp),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedTextField(
                    value = uiState.height,
                    onValueChange = viewModel::onHeightChange,
                    enabled = uiState.profileLoaded,
                    label = { Text("Height (cm)") },
                    shape = RoundedCornerShape(16.dp),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedTextField(
                    value = uiState.age,
                    onValueChange = viewModel::onAgeChange,
                    enabled = uiState.profileLoaded,
                    label = { Text("Age (years)") },
                    shape = RoundedCornerShape(16.dp),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.fillMaxWidth()
                )

                ExposedDropdownMenu(
                    label = "Gender",
                    options = listOf("Male", "Female"),
                    selectedOption = uiState.gender,
                    enabled = uiState.profileLoaded,
                    onOptionSelected = viewModel::onGenderChange
                )

                ExposedDropdownMenu(
                    label = "Activity Level",
                    options = listOf("Sedentary", "Lightly active", "Moderately active", "Very active", "Extra active"),
                    selectedOption = uiState.activityLevel,
                    enabled = uiState.profileLoaded,
                    onOptionSelected = viewModel::onActivityLevelChange
                )

                ExposedDropdownMenu(
                    label = "Goal",
                    options = listOf("Lose weight", "Maintain weight", "Gain weight"),
                    selectedOption = uiState.goal,
                    enabled = uiState.profileLoaded,
                    onOptionSelected = viewModel::onGoalChange
                )

                Text("AI targets are reference estimates, not medical advice. Local models run on your phone. Consult a doctor for personalised goals.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text("Calculation continues in the background using your selected AI model.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(modifier = Modifier.height(8.dp))

                PetuPillButton(
                    text = "Calculate & save targets",
                    onClick = viewModel::calculateTargets,
                    enabled = uiState.profileLoaded && !uiState.isLoading,
                    modifier = Modifier.fillMaxWidth(),
                )

                uiState.error?.takeIf { uiState.profileLoaded }?.let {
                    Text(text = it, color = MaterialTheme.colorScheme.error)
                }
            }
            if (uiState.isLoading) {
                CircularProgressIndicator(modifier = Modifier.align(Alignment.Center))
            }
        }
    }
}

@Composable
private fun ExposedDropdownMenu(
    label: String, options: List<String>, selectedOption: String, onOptionSelected: (String) -> Unit,
    enabled: Boolean = true,
) {
    PetuSelectField(label, selectedOption, Modifier.fillMaxWidth(), enabled = enabled) { close ->
        options.forEach { option ->
            PetuSelectOption(option, selected = option == selectedOption, onClick = { onOptionSelected(option); close() })
        }
    }
}
