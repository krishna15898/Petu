package com.example.petu.feature.nutrition.ui.capture

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.hilt.navigation.compose.hiltViewModel
import com.example.petu.core.designsystem.components.PetuPillButton
import com.example.petu.core.designsystem.components.PetuTopBar

@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun TextInputScreen(
    onNavigateBack: () -> Unit,
    onAnalysisComplete: (String) -> Unit,
    onAnalysisQueued: () -> Unit,
    analysisTimestamp: Long? = null,
    viewModel: TextInputViewModel = hiltViewModel(),
) {
    var text by remember { mutableStateOf("") }
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val keyboardController = LocalSoftwareKeyboardController.current
    val context = LocalContext.current
    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) {
        // Permission is optional: either answer returns the user to the pending meal.
        onAnalysisQueued()
    }

    fun showQueuedMeal() {
        if (
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            onAnalysisQueued()
        }
    }

    LaunchedEffect(Unit) {
        viewModel.navigationEvent.collect { effect ->
            when (effect) {
                is TextAnalysisEffect.Completed -> onAnalysisComplete(effect.jsonResult)
                TextAnalysisEffect.Queued -> showQueuedMeal()
            }
        }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(padding)
                .padding(horizontal = 18.dp)
                .padding(top = 4.dp, bottom = 12.dp),
        ) {
            PetuTopBar(title = "Describe Your Meal", onNavigateBack = onNavigateBack)

            Spacer(modifier = Modifier.height(8.dp))

            uiState.error?.let {
                Text(
                    text = it,
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.padding(bottom = 8.dp)
                )
            }

            OutlinedTextField(
                value = text,
                onValueChange = { text = it },
                label = { Text("e.g., 'One cup of milk tea with sugar'") },
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth(),
                // Set the number of lines for the text field
                minLines = 4,
                maxLines = 4,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(
                    onDone = {
                        if (text.isNotBlank() && !uiState.isLoading) {
                            keyboardController?.hide()
                            viewModel.performTextAnalysis(text, analysisTimestamp ?: System.currentTimeMillis())
                        }
                    }
                ),
                isError = uiState.error != null
            )

            Spacer(modifier = Modifier.height(20.dp))

            if (uiState.isLoading) {
                Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(modifier = Modifier.size(28.dp), strokeWidth = 3.dp)
                }
            } else {
                PetuPillButton(
                    text = "Analyze meal",
                    onClick = {
                        if (text.isNotBlank()) {
                            keyboardController?.hide()
                            viewModel.performTextAnalysis(text, analysisTimestamp ?: System.currentTimeMillis())
                        }
                    },
                    enabled = text.isNotBlank(),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}
