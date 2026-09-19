package com.example.petu.feature.nutrition.ui.analysis

import android.content.Context
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Done
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import coil.compose.rememberAsyncImagePainter
import com.example.petu.core.designsystem.components.PetuDatePickerDialog
import com.example.petu.core.designsystem.components.PetuListDivider
import com.example.petu.core.designsystem.components.PetuOutlineCard
import com.example.petu.core.designsystem.components.PetuPillButton
import com.example.petu.core.designsystem.components.PetuTopBar
import com.example.petu.core.designsystem.theme.PetuCream
import com.example.petu.core.designsystem.theme.PetuInk
import com.example.petu.core.designsystem.theme.PetuInkMuted
import com.example.petu.feature.nutrition.data.dto.ParsedNutritionResponse
import com.example.petu.feature.nutrition.domain.model.NutrientDetail
import kotlinx.coroutines.delay
import kotlinx.serialization.json.Json
import java.net.URLDecoder
import java.nio.charset.StandardCharsets
import java.text.SimpleDateFormat
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.Calendar
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class, ExperimentalComposeUiApi::class)
@Composable
fun AnalysisScreen(
    imageUriToAnalyze: Uri?,
    onNavigateToLog: () -> Unit,
    textAnalysisResultJson: String?,
    onNavigateBack: () -> Unit,
    viewModel: AnalysisViewModel = hiltViewModel(),
) {
    val context = LocalContext.current
    val keyboardController = LocalSoftwareKeyboardController.current
    val uiState by viewModel.uiState.collectAsState()
    var bitmapToSave by remember { mutableStateOf<Bitmap?>(null) }
    var editableResult by remember { mutableStateOf<ParsedNutritionResponse?>(null) }
    var isInEditMode by remember { mutableStateOf(false) }
    var showDeleteDialog by remember { mutableStateOf(false) }
    var showFavouriteMealDialog by remember { mutableStateOf(false) }

    var showDatePicker by remember { mutableStateOf(false) }

    var showAiEditDialog by remember { mutableStateOf(false) }
    var aiEditPrompt by remember { mutableStateOf("") }
    val aiEditFocusRequester = remember { FocusRequester() }

    LaunchedEffect(showAiEditDialog) {
        if (showAiEditDialog) {
            delay(100)
            aiEditFocusRequester.requestFocus()
            keyboardController?.show()
        }
    }

    if (showAiEditDialog) {
        AlertDialog(
            onDismissRequest = {
                keyboardController?.hide()
                showAiEditDialog = false
            },
            title = { Text("Edit with AI") },
            text = {
                OutlinedTextField(
                    value = aiEditPrompt,
                    onValueChange = { aiEditPrompt = it },
                    placeholder = { Text("Describe the change…") },
                    modifier = Modifier
                        .fillMaxWidth()
                        .focusRequester(aiEditFocusRequester),
                    minLines = 3,
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        editableResult?.let { viewModel.editWithAi(aiEditPrompt, it) }
                        keyboardController?.hide()
                        showAiEditDialog = false
                    },
                    enabled = aiEditPrompt.isNotBlank(),
                ) {
                    Text("Submit")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        keyboardController?.hide()
                        showAiEditDialog = false
                    },
                ) {
                    Text("Cancel")
                }
            },
        )
    }

    if (showDatePicker) {
        val initialDate = uiState.selectedDate
            ?.let { Instant.ofEpochMilli(it).atZone(ZoneId.systemDefault()).toLocalDate() }
            ?: LocalDate.now()
        PetuDatePickerDialog(
            initialDate = initialDate,
            onDismiss = { showDatePicker = false },
            onDateSelected = { date ->
                showDatePicker = false
                viewModel.setSelectedDate(date.year, date.monthValue - 1, date.dayOfMonth)
            },
        )
    }

    if (showFavouriteMealDialog) {
        var mealName by remember(editableResult?.foodName) {
            mutableStateOf(editableResult?.foodName.orEmpty())
        }
        AlertDialog(
            onDismissRequest = { showFavouriteMealDialog = false },
            title = { Text("Favourite meal") },
            text = {
                OutlinedTextField(
                    value = mealName,
                    onValueChange = { mealName = it },
                    label = { Text("Meal name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        editableResult?.let { viewModel.saveMealAsPreset(mealName.trim(), it) }
                        showFavouriteMealDialog = false
                    },
                    enabled = mealName.isNotBlank(),
                ) {
                    Text("Save favourite")
                }
            },
            dismissButton = {
                TextButton(onClick = { showFavouriteMealDialog = false }) {
                    Text("Cancel")
                }
            },
        )
    }

    LaunchedEffect(uiState.analysisResult) {
        editableResult = uiState.analysisResult
    }

    LaunchedEffect(Unit) {
        viewModel.feedbackEvent.collect { message ->
            Toast.makeText(context, message, Toast.LENGTH_LONG).show()
        }
    }

    LaunchedEffect(Unit) {
        viewModel.navigationEvent.collect { onNavigateToLog() }
    }

    LaunchedEffect(Unit) {
        viewModel.navigateBackEvent.collect { onNavigateBack() }
    }

    LaunchedEffect(imageUriToAnalyze, textAnalysisResultJson) {
        if (imageUriToAnalyze != null) {
            val bitmap = uriToBitmap(context, imageUriToAnalyze)
            bitmapToSave = bitmap
            bitmap?.let { viewModel.analyzeImage(it, imageUriToAnalyze) }
        } else if (textAnalysisResultJson != null) {
            runCatching {
                val decodedJson = URLDecoder.decode(textAnalysisResultJson, StandardCharsets.UTF_8.name())
                Json.decodeFromString<ParsedNutritionResponse>(decodedJson)
            }.onSuccess { editableResult = it }
        }
    }

    val imageToShow = uiState.imageUri ?: imageUriToAnalyze

    if (showDeleteDialog) {
        AlertDialog(
            onDismissRequest = { showDeleteDialog = false },
            title = { Text("Delete meal") },
            text = { Text("Are you sure you want to permanently delete this meal log?") },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.deleteMeal()
                        showDeleteDialog = false
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                ) {
                    Text("Delete")
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteDialog = false }) {
                    Text("Cancel")
                }
            },
        )
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
    ) { padding ->
        Box(modifier = Modifier.fillMaxSize()) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .padding(horizontal = 18.dp)
                    .padding(top = 4.dp, bottom = 8.dp),
            ) {
                PetuTopBar(
                    title = "Nutrients",
                    onNavigateBack = onNavigateBack,
                    actions = {
                        if (editableResult != null) {
                            IconButton(onClick = { showFavouriteMealDialog = true }) {
                                Icon(
                                    imageVector = Icons.Default.Bookmark,
                                    contentDescription = "Favourite meal",
                                    tint = PetuInkMuted,
                                )
                            }
                        }
                        if (uiState.isEditingLoggedMeal) {
                            IconButton(onClick = { showDeleteDialog = true }) {
                                Icon(
                                    imageVector = Icons.Default.Delete,
                                    contentDescription = "Delete meal",
                                    tint = MaterialTheme.colorScheme.error,
                                )
                            }
                        }
                    },
                )

                if (imageToShow != null) {
                    Image(
                        painter = rememberAsyncImagePainter(imageToShow),
                        contentDescription = "Food image",
                        modifier = Modifier
                            .heightIn(max = 180.dp)
                            .fillMaxWidth(),
                        contentScale = ContentScale.Fit,
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                }

                if (uiState.isLoading && editableResult == null) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f),
                        contentAlignment = Alignment.Center,
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            CircularProgressIndicator()
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                "Analyzing…",
                                color = PetuInkMuted,
                                style = MaterialTheme.typography.bodyMedium,
                            )
                        }
                    }
                }

                editableResult?.let { currentResult ->
                    if (isInEditMode) {
                        InlineFoodNameEditor(
                            value = currentResult.foodName,
                            onValueChange = { newName ->
                                editableResult = currentResult.copy(foodName = newName)
                            },
                        )
                    } else {
                        Text(
                            text = currentResult.foodName,
                            style = MaterialTheme.typography.headlineMedium,
                            color = PetuInk,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        if (!isInEditMode) {
                            TextButton(
                                onClick = {
                                    aiEditPrompt = ""
                                    showAiEditDialog = true
                                },
                            ) {
                                Icon(
                                    imageVector = Icons.Default.AutoAwesome,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp),
                                )
                                Spacer(Modifier.width(4.dp))
                                Text("Edit with AI")
                            }
                        }
                        TextButton(onClick = { isInEditMode = !isInEditMode }) {
                            Icon(
                                imageVector = if (isInEditMode) Icons.Default.Done else Icons.Default.Edit,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(Modifier.width(4.dp))
                            Text(if (isInEditMode) "Done" else "Edit")
                        }
                    }

                    val listState = rememberLazyListState()
                    PetuOutlineCard(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f),
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
                    ) {
                        Box(modifier = Modifier.fillMaxSize()) {
                            LazyColumn(
                                state = listState,
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(end = if (currentResult.nutrients.size > 5) 8.dp else 0.dp),
                            ) {
                                items(currentResult.nutrients.size) { index ->
                                    val nutrient = currentResult.nutrients[index]
                                    if (isInEditMode) {
                                        EditableNutrientRow(
                                            nutrient = nutrient,
                                            onAmountChange = { newAmount ->
                                                val updatedNutrients = currentResult.nutrients.toMutableList()
                                                updatedNutrients[index] = updatedNutrients[index].copy(amount = newAmount)
                                                editableResult = currentResult.copy(nutrients = updatedNutrients)
                                            },
                                        )
                                    } else {
                                        NutrientRow(nutrient = nutrient)
                                    }
                                    if (index != currentResult.nutrients.lastIndex) PetuListDivider()
                                }
                            }
                            if (currentResult.nutrients.size > 5) {
                                NutrientScrollbar(
                                    state = listState,
                                    itemCount = currentResult.nutrients.size,
                                    modifier = Modifier.align(Alignment.CenterEnd),
                                )
                            }
                        }
                    }

                    uiState.error?.let { error ->
                        Text(
                            text = error,
                            color = MaterialTheme.colorScheme.error,
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 8.dp),
                        )
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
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
                                        val image = bitmapToSave
                                        if (image != null) {
                                            viewModel.saveMeal(result, image)
                                        } else {
                                            viewModel.saveMeal(result)
                                        }
                                    }
                                }
                            },
                            enabled = editableResult != null && !uiState.isLoading,
                        )
                    }
                }

                if (editableResult == null && !uiState.isLoading) {
                    uiState.error?.let { error ->
                        Text(
                            text = error,
                            color = MaterialTheme.colorScheme.error,
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.padding(top = 12.dp),
                        )
                    }
                    Spacer(modifier = Modifier.weight(1f))
                }
            }

            if (uiState.isLoading && editableResult != null) {
                Surface(
                    modifier = Modifier
                        .fillMaxSize()
                        .clickable(enabled = false) {},
                    color = Color.Black.copy(alpha = 0.5f),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        CircularProgressIndicator()
                    }
                }
            }
        }
    }
}
@Composable
private fun InlineFoodNameEditor(
    value: String,
    onValueChange: (String) -> Unit,
) {
    BasicTextField(
        value = value,
        onValueChange = onValueChange,
        textStyle = MaterialTheme.typography.headlineMedium.copy(
            color = PetuInk,
            textAlign = TextAlign.Center,
        ),
        modifier = Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f), RoundedCornerShape(8.dp))
            .padding(horizontal = 8.dp, vertical = 6.dp),
    )
}

@Composable
fun NutrientRow(nutrient: NutrientDetail) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 55.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = nutrient.name,
            style = MaterialTheme.typography.bodyLarge,
            color = PetuInk,
            modifier = Modifier.weight(1f),
        )
        Text(
            text = formatNutrientAmount(nutrient.amount),
            style = MaterialTheme.typography.bodyMedium,
            color = PetuInkMuted,
            textAlign = TextAlign.End,
            modifier = Modifier.widthIn(min = 68.dp, max = 104.dp),
        )
        Text(
            text = nutrient.unit,
            style = MaterialTheme.typography.bodyMedium,
            color = PetuInkMuted,
            modifier = Modifier
                .padding(start = 8.dp)
                .width(40.dp),
        )
    }
}

@Composable
fun EditableNutrientRow(
    nutrient: NutrientDetail,
    onAmountChange: (Double) -> Unit,
) {
    var text by remember(nutrient.name, nutrient.amount) {
        mutableStateOf(formatNutrientAmount(nutrient.amount))
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 55.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = nutrient.name,
            style = MaterialTheme.typography.bodyLarge,
            color = PetuInk,
            modifier = Modifier.weight(1f),
        )
        BasicTextField(
            value = text,
            onValueChange = { newValue ->
                val filtered = newValue.filter { it.isDigit() || it == '.' }
                if (filtered.count { it == '.' } <= 1 && filtered.length <= 12) {
                    text = filtered
                    filtered.toDoubleOrNull()?.let(onAmountChange)
                }
            },
            textStyle = MaterialTheme.typography.bodyMedium.copy(
                color = PetuInk,
                textAlign = TextAlign.End,
            ),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            singleLine = true,
            modifier = Modifier
                .widthIn(min = 68.dp, max = 104.dp)
                .background(
                    MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.42f),
                    RoundedCornerShape(8.dp),
                )
                .padding(horizontal = 8.dp, vertical = 6.dp),
        )
        Text(
            text = nutrient.unit,
            style = MaterialTheme.typography.bodyMedium,
            color = PetuInkMuted,
            modifier = Modifier
                .padding(start = 8.dp)
                .width(40.dp),
        )
    }
}

private fun formatNutrientAmount(value: Double): String =
    java.math.BigDecimal.valueOf(value).stripTrailingZeros().toPlainString()

@Composable
private fun NutrientScrollbar(
    state: LazyListState,
    itemCount: Int,
    modifier: Modifier = Modifier,
) {
    val visibleItems = state.layoutInfo.visibleItemsInfo.size.coerceAtLeast(1)
    if (itemCount <= visibleItems) return

    val firstVisible = state.firstVisibleItemIndex
    val denominator = (itemCount - visibleItems).coerceAtLeast(1)
    val scrollFraction = (firstVisible.toFloat() / denominator).coerceIn(0f, 1f)
    val thumbFraction = (visibleItems.toFloat() / itemCount).coerceIn(0.18f, 1f)

    BoxWithConstraints(
        modifier = modifier
            .fillMaxHeight()
            .width(4.dp)
            .padding(vertical = 8.dp),
    ) {
        val thumbHeight = maxHeight * thumbFraction
        val travel = maxHeight - thumbHeight
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f),
                    RoundedCornerShape(2.dp),
                ),
        )
        Box(
            modifier = Modifier
                .offset(y = travel * scrollFraction)
                .width(4.dp)
                .height(thumbHeight)
                .background(PetuInkMuted.copy(alpha = 0.65f), RoundedCornerShape(2.dp)),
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
