package com.example.petu.feature.nutrition.ui.analysis

import android.content.Context
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.net.Uri
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Done
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import coil.compose.rememberAsyncImagePainter
import com.example.petu.core.designsystem.components.PetuListDivider
import com.example.petu.core.designsystem.components.PetuOutlineCard
import com.example.petu.core.designsystem.components.PetuPillButton
import com.example.petu.core.designsystem.components.PetuTopBar
import com.example.petu.core.designsystem.theme.InstrumentSerif
import com.example.petu.core.designsystem.theme.PetuCream
import com.example.petu.core.designsystem.theme.PetuInk
import com.example.petu.core.designsystem.theme.PetuInkMuted
import com.example.petu.feature.nutrition.domain.model.NutrientDetail
import com.example.petu.feature.nutrition.data.dto.ParsedNutritionResponse
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json
import java.net.URLDecoder
import java.nio.charset.StandardCharsets
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AnalysisScreen(
    imageUriToAnalyze: Uri?,
    onNavigateToLog: () -> Unit,
    textAnalysisResultJson: String?,
    onNavigateBack: () -> Unit,
    viewModel: AnalysisViewModel = hiltViewModel()
) {
    val context = LocalContext.current
    val uiState by viewModel.uiState.collectAsState()
    var bitmapToSave by remember { mutableStateOf<Bitmap?>(null) }
    var editableResult by remember { mutableStateOf<ParsedNutritionResponse?>(null) }
    var isInEditMode by remember { mutableStateOf(false) }
    var showDeleteDialog by remember { mutableStateOf(false) }
    var showSavePresetDialog by remember { mutableStateOf(false) }
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    var showDatePicker by remember { mutableStateOf(false) }
    val datePickerState = rememberDatePickerState()
    val confirmEnabled = remember {
        derivedStateOf { datePickerState.selectedDateMillis != null }
    }

    var showAiEditDialog by remember { mutableStateOf(false) }
    var aiEditPrompt by remember { mutableStateOf("") }

    if (showAiEditDialog) {
        AlertDialog(
            onDismissRequest = { showAiEditDialog = false },
            title = { Text("Edit with AI") },
            text = {
                OutlinedTextField(
                    value = aiEditPrompt,
                    onValueChange = { aiEditPrompt = it },
                    label = { Text("Describe the change...") },
                    placeholder = { Text("e.g., \"I had 2 and a half of these pancakes\"") }
                )
            },
            confirmButton = {
                Button(onClick = {
                    editableResult?.let {
                        viewModel.editWithAi(aiEditPrompt, it)
                    }
                    showAiEditDialog = false
                }) {
                    Text("Submit")
                }
            },
            dismissButton = {
                TextButton(onClick = { showAiEditDialog = false }) {
                    Text("Cancel")
                }
            }
        )
    }


    if (showDatePicker) {
        DatePickerDialog(
            onDismissRequest = {
                showDatePicker = false
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showDatePicker = false
                        datePickerState.selectedDateMillis?.let {
                            val calendar = Calendar.getInstance()
                            calendar.timeInMillis = it
                            viewModel.setSelectedDate(
                                calendar.get(Calendar.YEAR),
                                calendar.get(Calendar.MONTH),
                                calendar.get(Calendar.DAY_OF_MONTH)
                            )
                        }
                    },
                    enabled = confirmEnabled.value
                ) {
                    Text("OK")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        showDatePicker = false
                    }
                ) {
                    Text("Cancel")
                }
            }
        ) {
            DatePicker(state = datePickerState)
        }
    }

    if (showSavePresetDialog) {
        var mealName by remember { mutableStateOf(editableResult?.foodName ?: "") }
        AlertDialog(
            onDismissRequest = { showSavePresetDialog = false },
            title = { Text("Save as Preset") },
            text = {
                OutlinedTextField(
                    value = mealName,
                    onValueChange = { mealName = it },
                    label = { Text("Meal Name") },
                    singleLine = true
                )
            },
            confirmButton = {
                Button(onClick = {
                    editableResult?.let {
                        viewModel.saveMealAsPreset(mealName, it)
                        scope.launch {
                            snackbarHostState.showSnackbar("Meal saved!")
                        }
                    }
                    showSavePresetDialog = false
                }) {
                    Text("Save")
                }
            },
            dismissButton = {
                TextButton(onClick = { showSavePresetDialog = false }) {
                    Text("Cancel")
                }
            }
        )
    }


    // This effect now handles both initial load and subsequent updates from the ViewModel
    LaunchedEffect(uiState.analysisResult) {
        editableResult = uiState.analysisResult
    }

    LaunchedEffect(Unit) {
        viewModel.navigationEvent.collect {
            onNavigateToLog()
        }
    }

    LaunchedEffect(Unit) {
        viewModel.navigateBackEvent.collect {
            onNavigateBack()
        }
    }

    LaunchedEffect(imageUriToAnalyze, textAnalysisResultJson) {
        if (imageUriToAnalyze != null) {
            val bitmap = uriToBitmap(context, imageUriToAnalyze)
            bitmapToSave = bitmap
            bitmap?.let { viewModel.analyzeImage(it, imageUriToAnalyze) }
        } else if (textAnalysisResultJson != null) {
            // --- MODIFICATION START ---
            try {
                // Decode the URL-encoded string to convert '+' back to spaces
                val decodedJson = URLDecoder.decode(textAnalysisResultJson, StandardCharsets.UTF_8.name())
                // Parse the corrected JSON string
                val result = Json.decodeFromString<ParsedNutritionResponse>(decodedJson)
                editableResult = result
            } catch (e: Exception) {
                // Handle any potential errors during decoding or parsing
                e.printStackTrace()
            }
            // --- MODIFICATION END ---
        }
    }

    val imageToShow = uiState.imageUri ?: imageUriToAnalyze

    if (showDeleteDialog) {
        AlertDialog(
            onDismissRequest = { showDeleteDialog = false },
            title = { Text("Delete Meal") },
            text = { Text("Are you sure you want to permanently delete this meal log?") },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.deleteMeal()
                        showDeleteDialog = false
                        // Navigation will be handled by the LaunchedEffect
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                ) {
                    Text("Yes, Delete")
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteDialog = false }) {
                    Text("Cancel")
                }
            }
        )
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        // Nested inside the shell's own Scaffold (persistent bottom nav bar, already
        // navigationBarsPadding()-aware) - reserving system-bar insets again here
        // double-counts space the shell already cleared, showing up as a gap between
        // this screen's content (e.g. the Change Date/Save Meal row) and the bottom bar.
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        snackbarHost = { SnackbarHost(snackbarHostState) },
        floatingActionButton = {
            if (isInEditMode) {
                FloatingActionButton(
                    onClick = { isInEditMode = false }, // Switch back to view mode
                    containerColor = PetuInk,
                    contentColor = PetuCream,
                ) {
                    Icon(imageVector = Icons.Default.Done, contentDescription = "Confirm Edits")
                }
            }
        }
    ) { padding ->
        Box(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.Center
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .padding(horizontal = 18.dp)
                    .padding(top = 14.dp, bottom = 16.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                PetuTopBar(
                    title = "Analysis",
                    onNavigateBack = onNavigateBack,
                    actions = {
                        // Show save preset icon only when viewing a result
                        if (editableResult != null) {
                            IconButton(onClick = { showSavePresetDialog = true }) {
                                Icon(
                                    imageVector = Icons.Default.Bookmark,
                                    contentDescription = "Save the meal",
                                    tint = PetuInkMuted,
                                )
                            }
                        }
                        // Show delete icon only when editing a logged meal
                        if (uiState.isEditingLoggedMeal) {
                            IconButton(onClick = { showDeleteDialog = true }) {
                                Icon(
                                    imageVector = Icons.Default.Delete,
                                    contentDescription = "Delete Saved Meal",
                                    tint = MaterialTheme.colorScheme.error
                                )
                            }
                        }
                    },
                )

                if (imageToShow != null) {
                    Image(
                        painter = rememberAsyncImagePainter(imageToShow),
                        contentDescription = "Food image",
                        modifier = Modifier.height(220.dp).fillMaxWidth(),
                        contentScale = ContentScale.Fit
                    )
                }
                Spacer(modifier = Modifier.height(16.dp))

                if (uiState.isLoading && editableResult == null) {
                    CircularProgressIndicator()
                    Spacer(modifier = Modifier.height(8.dp))
                    Text("Analyzing...", color = PetuInkMuted, style = MaterialTheme.typography.bodyMedium)
                }

                editableResult?.let { currentResult ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        if (isInEditMode) {
                            OutlinedTextField(
                                value = currentResult.foodName,
                                onValueChange = { newName ->
                                    editableResult = currentResult.copy(foodName = newName)
                                },
                                label = { Text("Food Name") },
                                modifier = Modifier.weight(1f)
                            )
                        } else {
                            Text(
                                text = currentResult.foodName,
                                fontFamily = InstrumentSerif,
                                style = MaterialTheme.typography.headlineMedium,
                                color = PetuInk,
                                modifier = Modifier.weight(1f)
                            )
                            // MODIFICATION: The Edit button is now always visible if there is data,
                            // allowing edits for both new and saved meals.
                            Row {
                                TextButton(onClick = { showAiEditDialog = true }) {
                                    Icon(
                                        imageVector = Icons.Default.AutoAwesome,
                                        contentDescription = "Edit with AI",
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(Modifier.width(4.dp))
                                    Text("Edit with AI")
                                }

                                TextButton(onClick = { isInEditMode = true }) {
                                    Icon(Icons.Default.Edit, contentDescription = "Edit", modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Edit")
                                }
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(14.dp))

                    PetuOutlineCard(
                        modifier = Modifier.fillMaxWidth().weight(1f),
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
                    ) {
                        LazyColumn(modifier = Modifier.fillMaxWidth().weight(1f)) {
                            items(currentResult.nutrients.size) { index ->
                                val nutrient = currentResult.nutrients[index]
                                if (isInEditMode) {
                                    EditableNutrientRow(
                                        nutrient = nutrient,
                                        onAmountChange = { newAmount ->
                                            val updatedNutrients = currentResult.nutrients.toMutableList()
                                            updatedNutrients[index] = updatedNutrients[index].copy(
                                                amount = newAmount.toDoubleOrNull() ?: 0.0 // Convert to Double, default to 0.0 if invalid
                                            )
                                            editableResult = currentResult.copy(nutrients = updatedNutrients)
                                        }
                                    )
                                } else {
                                    NutrientRow(nutrient = nutrient)
                                }
                                if (index != currentResult.nutrients.lastIndex) PetuListDivider()
                            }
                        }
                    }
                }

                uiState.error?.let { error ->
                    Text(text = "Error: $error", color = MaterialTheme.colorScheme.error)
                }

                Spacer(modifier = Modifier.height(16.dp))
                if (!isInEditMode) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        TextButton(onClick = { showDatePicker = true }) {
                            val dateFormat = SimpleDateFormat("dd/MM/yyyy", Locale.getDefault())
                            val dateString = uiState.selectedDate?.let {
                                dateFormat.format(Date(it))
                            } ?: "Change Date"
                            Text(dateString)
                        }
                        PetuPillButton(
                            text = if (uiState.isEditingLoggedMeal) "Update Meal" else "Save Meal",
                            onClick = {
                                val result = editableResult
                                if (result != null) {
                                    if (uiState.isEditingLoggedMeal) {
                                        viewModel.updateMeal(result)
                                    } else {
                                        // Call the correct saveMeal overload based on whether we have a bitmap
                                        val image = bitmapToSave
                                        if (image != null) {
                                            viewModel.saveMeal(result, image)
                                        } else {
                                            viewModel.saveMeal(result)
                                        }
                                    }
                                }
                            },
                            enabled = editableResult != null && !uiState.isLoading
                        )
                    }
                }
            }
            // Show loading indicator overlay when AI is editing
            if (uiState.isLoading && editableResult != null) {
                Surface(
                    modifier = Modifier
                        .fillMaxSize()
                        .clickable(enabled = false) {}, // Prevent clicks
                    color = Color.Black.copy(alpha = 0.5f)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        CircularProgressIndicator()
                    }
                }
            }
        }
    }
}

// --- Helper composables (NutrientRow, EditableNutrientRow, uriToBitmap) remain unchanged ---
@Composable
fun NutrientRow(nutrient: NutrientDetail) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 12.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(text = nutrient.name, style = MaterialTheme.typography.bodyLarge, color = PetuInk)
        Text(text = "${nutrient.amount} ${nutrient.unit}", style = MaterialTheme.typography.bodyMedium, color = PetuInkMuted)
    }
}

@Composable
fun EditableNutrientRow(
    nutrient: NutrientDetail,
    onAmountChange: (String) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(text = nutrient.name, style = MaterialTheme.typography.bodyLarge, color = PetuInk, modifier = Modifier.weight(1f))
        OutlinedTextField(
            value = nutrient.amount.toString(),
            onValueChange = onAmountChange,
            modifier = Modifier.weight(0.7f),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            singleLine = true,
            textStyle = LocalTextStyle.current.copy(textAlign = TextAlign.End)
        )
        Text(
            text = nutrient.unit,
            style = MaterialTheme.typography.bodyMedium,
            color = PetuInkMuted,
            modifier = Modifier
                .padding(start = 8.dp)
                .width(40.dp)
        )
    }
}

private fun uriToBitmap(context: Context, uri: Uri): Bitmap? {
    return try {
        val source = ImageDecoder.createSource(context.contentResolver, uri)
        ImageDecoder.decodeBitmap(source)
    } catch (e: Exception) {
        e.printStackTrace()
        null
    }
}
