package com.mrperfectlyfine.petu.feature.nutrition.ui.analysis

import com.mrperfectlyfine.petu.core.designsystem.components.PetuActionButton
import com.mrperfectlyfine.petu.core.designsystem.components.PetuActionStyle

import android.content.res.Configuration
import android.graphics.Bitmap
import android.net.Uri
import com.mrperfectlyfine.petu.feature.nutrition.util.decodeMealBitmap
import android.widget.Toast
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Done
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.RotateRight
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import coil.compose.AsyncImagePainter
import coil.compose.rememberAsyncImagePainter
import com.mrperfectlyfine.petu.core.designsystem.components.PetuDatePickerDialog
import com.mrperfectlyfine.petu.core.designsystem.components.PetuListDivider
import com.mrperfectlyfine.petu.core.designsystem.components.PetuOutlineCard
import com.mrperfectlyfine.petu.core.designsystem.components.PetuOutlinedPillButton
import com.mrperfectlyfine.petu.core.designsystem.components.PetuEditableRow
import com.mrperfectlyfine.petu.core.designsystem.components.PetuPillButton
import com.mrperfectlyfine.petu.core.designsystem.components.PetuTopBar
import com.mrperfectlyfine.petu.feature.nutrition.data.dto.ParsedNutritionResponse
import com.mrperfectlyfine.petu.feature.nutrition.domain.ai.NutritionResultNormalizer
import com.mrperfectlyfine.petu.feature.nutrition.domain.model.NutrientDetail
import com.mrperfectlyfine.petu.feature.nutrition.domain.model.Nutrients
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import java.net.URLDecoder
import java.nio.charset.StandardCharsets
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AnalysisScreen(
    imageUriToAnalyze: Uri?, onNavigateToLog: () -> Unit, textAnalysisResultJson: String?,
    onNavigateBack: () -> Unit, viewModel: AnalysisViewModel = hiltViewModel(),
    onNavigateToToday: () -> Unit = onNavigateToLog,
) {
    val context = LocalContext.current
    val keyboard = LocalSoftwareKeyboardController.current
    val focus = LocalFocusManager.current
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    var draftJson by rememberSaveable { mutableStateOf<String?>(null) }
    var originalDraftJson by rememberSaveable { mutableStateOf<String?>(null) }
    var adoptedAiRevision by rememberSaveable { mutableStateOf<String?>(null) }
    var editing by rememberSaveable { mutableStateOf(false) }
    var showAi by rememberSaveable { mutableStateOf(false) }
    var showFavourite by rememberSaveable { mutableStateOf(false) }
    var showDelete by rememberSaveable { mutableStateOf(false) }
    var showDate by rememberSaveable { mutableStateOf(false) }
    var prompt by rememberSaveable { mutableStateOf("") }
    var loadError by rememberSaveable { mutableStateOf<String?>(null) }
    var bitmap by remember { mutableStateOf<Bitmap?>(null) }
    var readingImage by remember { mutableStateOf(false) }
    val draft = remember(draftJson) { draftJson?.let { runCatching { Json.decodeFromString(NutritionDraft.serializer(), it) }.getOrNull() } }
    val originalDraft = remember(originalDraftJson) {
        originalDraftJson?.let { Json.decodeFromString(NutritionDraft.serializer(), it) }
    }
    val hasChanges = state.isEditingLoggedMeal && hasUnsavedNutritionChanges(
        draft, originalDraft, state.selectedDate, state.timestamp,
    )
    val parsed = draft?.parsedOrNull()
    val busy = state.isLoading || state.isSavingMeal || state.isRotatingPhoto || readingImage
    fun updateDraft(value: NutritionDraft) { draftJson = Json.encodeToString(NutritionDraft.serializer(), value) }

    LaunchedEffect(state.analysisResult, state.isLoading, state.error, state.aiResultRevision) {
        val result = state.analysisResult
        if (!state.isLoading && state.error == null && result != null) {
            if (state.isEditingLoggedMeal && originalDraftJson == null) {
                originalDraftJson = Json.encodeToString(NutritionDraft.serializer(), NutritionDraft.from(result))
            }
            val adopted = adoptNutritionResult(draft, result, state.aiResultRevision, adoptedAiRevision)
            if (adopted != draft) updateDraft(adopted)
            if (state.aiResultRevision != null) adoptedAiRevision = state.aiResultRevision
        }
    }
    LaunchedEffect(imageUriToAnalyze, textAnalysisResultJson) {
        if (imageUriToAnalyze != null) {
            readingImage = true
            try {
                bitmap = withContext(Dispatchers.IO) { decodeMealBitmap(context, imageUriToAnalyze) }
                if (draftJson == null && state.analysisResult == null && !state.isLoading) {
                    bitmap?.let { viewModel.analyzeImage(it, imageUriToAnalyze) }
                }
            } catch (cancelled: CancellationException) { throw cancelled }
            catch (_: Exception) { loadError = "Couldn't read this photo. Go back and choose it again." }
            finally { readingImage = false }
        } else if (textAnalysisResultJson != null && draftJson == null) {
            runCatching {
                Json.decodeFromString(
                    ParsedNutritionResponse.serializer(),
                    URLDecoder.decode(textAnalysisResultJson, StandardCharsets.UTF_8.name()),
                )
            }.onSuccess { updateDraft(NutritionDraft.from(NutritionResultNormalizer.normalize(it))) }
                .onFailure { loadError = "Couldn't read this meal. Go back and try again." }
        }
    }
    LaunchedEffect(viewModel) { viewModel.feedbackEvent.collect { Toast.makeText(context, it, Toast.LENGTH_LONG).show() } }
    LaunchedEffect(viewModel) { viewModel.navigationEvent.collect { onNavigateToLog() } }
    LaunchedEffect(viewModel) { viewModel.navigateBackEvent.collect { onNavigateBack() } }
    LaunchedEffect(viewModel) { viewModel.navigateToTodayEvent.collect { onNavigateToToday() } }

    if (showAi) {
        val requester = remember { FocusRequester() }
        AlertDialog(onDismissRequest = { showAi = false; keyboard?.hide() }, title = { Text("Edit with AI") }, text = {
            OutlinedTextField(prompt, { prompt = it }, placeholder = { Text("Describe the change…") }, minLines = 3,
                modifier = Modifier.fillMaxWidth().focusRequester(requester))
            LaunchedEffect(Unit) { withFrameNanos { }; requester.requestFocus(); keyboard?.show() }
        }, confirmButton = {
            PetuActionButton(enabled = prompt.isNotBlank() && parsed != null && !busy, onClick = {
                parsed?.let { viewModel.editWithAi(prompt.trim(), it, bitmap) }; showAi = false; keyboard?.hide()
            }, style = PetuActionStyle.Primary) { Text("Apply") }
        }, dismissButton = { PetuActionButton(onClick = { showAi = false; keyboard?.hide() }) { Text("Cancel") } })
    }
    if (showFavourite) {
        var name by rememberSaveable { mutableStateOf(draft?.name.orEmpty()) }
        AlertDialog(onDismissRequest = { showFavourite = false }, title = { Text("Favourite meal") },
            text = { OutlinedTextField(name, { name = it }, label = { Text("Meal name") }, singleLine = true) },
            confirmButton = { PetuActionButton(enabled = name.isNotBlank() && parsed != null, onClick = {
                parsed?.let { viewModel.saveMealAsPreset(name.trim(), it) }; showFavourite = false
            }, style = PetuActionStyle.Primary) { Text("Save favourite") } }, dismissButton = { PetuActionButton(onClick = { showFavourite = false }) { Text("Cancel") } })
    }
    if (showDelete) AlertDialog(onDismissRequest = { showDelete = false }, title = { Text("Delete meal?") },
        text = { Text("This removes the meal from your log.") },
        confirmButton = { PetuActionButton(onClick = { showDelete = false; viewModel.deleteMeal() }, style = PetuActionStyle.Destructive) { Text("Delete", color = MaterialTheme.colorScheme.error) } },
        dismissButton = { PetuActionButton(onClick = { showDelete = false }) { Text("Cancel") } })
    if (showDate) {
        val initial = (state.selectedDate ?: state.timestamp)?.let { Instant.ofEpochMilli(it).atZone(ZoneId.systemDefault()).toLocalDate() } ?: LocalDate.now()
        PetuDatePickerDialog(initialDate = initial, onDismiss = { showDate = false }, onDateSelected = {
            viewModel.setSelectedDate(it.year, it.monthValue - 1, it.dayOfMonth); showDate = false
        })
    }

    val terminalError = (state.error ?: loadError).takeIf { !busy && draft == null }
    val configuration = LocalConfiguration.current
    // Editing scrolls the whole page so the keyboard cannot squeeze nutrients below the photo/title.
    val pageScroll = editing || configuration.orientation == Configuration.ORIENTATION_LANDSCAPE || configuration.fontScale >= 1.4f
    val listState = rememberLazyListState()
    val pageListState = rememberLazyListState()
    BoxWithConstraints(Modifier.fillMaxSize().imePadding().padding(horizontal = 18.dp).padding(top = 4.dp, bottom = 8.dp)) {
        val photoHeight = minOf(180.dp, maxHeight * 0.22f)
        val header: @Composable () -> Unit = {
            PetuTopBar(title = "Nutrients", onNavigateBack = onNavigateBack, actions = {
                if (draft != null) IconButton(onClick = { showFavourite = true }, enabled = parsed != null && !busy) {
                    Icon(Icons.Default.Bookmark, contentDescription = "Favourite meal")
                }
                if (state.isEditingLoggedMeal) IconButton(onClick = { showDelete = true }, enabled = !busy) {
                    Icon(Icons.Default.Delete, contentDescription = "Delete meal", tint = MaterialTheme.colorScheme.error)
                }
            })
            val uri = state.imageUri ?: imageUriToAnalyze
            // On a terminal analysis error, lead with the actionable error state
            // instead of leaving a small photo above a mostly-empty page.
            if (uri != null && terminalError == null) {
                val painter = rememberAsyncImagePainter(uri)
                if (painter.state !is AsyncImagePainter.State.Error) Box(Modifier.fillMaxWidth().height(photoHeight)) {
                    Image(painter, contentDescription = "Meal photo", contentScale = ContentScale.Fit,
                        modifier = Modifier.fillMaxSize().clip(RoundedCornerShape(16.dp)))
                    if (state.imageFileName != null) IconButton(
                        onClick = viewModel::rotatePhoto, enabled = !busy,
                        modifier = Modifier.align(Alignment.BottomEnd)
                            .background(MaterialTheme.colorScheme.surfaceContainerHigh, CircleShape),
                    ) { Icon(Icons.Default.RotateRight, contentDescription = "Rotate photo") }
                }
            }
            if (draft != null) {
                BasicTextField(draft.name, { updateDraft(draft.copy(name = it.take(200))) }, readOnly = !editing || busy,
                    textStyle = MaterialTheme.typography.headlineMedium.copy(color = MaterialTheme.colorScheme.onSurface, textAlign = TextAlign.Center),
                    maxLines = 3, modifier = Modifier.fillMaxWidth().padding(top = 6.dp)
                        .background(if (editing) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.3f) else MaterialTheme.colorScheme.background,
                            RoundedCornerShape(8.dp)).padding(horizontal = 8.dp, vertical = 6.dp).semantics { contentDescription = "Meal name" })
                if (state.isEditingLoggedMeal && (editing || hasChanges)) {
                    val date = (state.selectedDate ?: state.timestamp)?.let {
                        Instant.ofEpochMilli(it).atZone(ZoneId.systemDefault()).toLocalDate()
                    }
                    PetuOutlinedPillButton(
                        text = date?.format(DateTimeFormatter.ofPattern("dd/MM/yyyy")) ?: "Change date",
                        onClick = { showDate = true }, enabled = !busy,
                        modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                    )
                }
            }
        }
        val footer: @Composable () -> Unit = {
            val error = state.error ?: loadError
            if (draft != null) {
                error?.let {
                    Text(
                        it,
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(top = 6.dp),
                    )
                }
            }
            if (editing && parsed == null) Text("Enter a meal name and a valid, non-negative amount for every nutrient.",
                color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 6.dp))
            if (draft != null) {
                val showingSave = state.isEditingLoggedMeal && (editing || hasChanges)
                Row(
                    Modifier.fillMaxWidth().padding(top = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    if (!showingSave) PetuActionButton(
                        onClick = { prompt = ""; showAi = true },
                        enabled = !editing && parsed != null && !busy,
                        modifier = Modifier.weight(1f),
                    ) {
                        Icon(Icons.Default.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp)); Text("Edit with AI")
                    }
                    PetuActionButton(
                        enabled = !busy && (!editing || parsed != null),
                        modifier = Modifier.weight(1f),
                        onClick = {
                            editing = !editing
                            if (!editing) { focus.clearFocus(); keyboard?.hide() }
                        },
                    ) {
                        Icon(if (editing) Icons.Default.Done else Icons.Default.Edit, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp)); Text(if (editing) "Done" else "Edit")
                    }
                    if (showingSave) PetuPillButton(
                        text = "Save changes", enabled = parsed != null && !busy,
                        modifier = Modifier.weight(1f),
                        onClick = {
                            focus.clearFocus(); keyboard?.hide()
                            parsed?.let(viewModel::updateMeal)
                        },
                    )
                }
                if (!state.isEditingLoggedMeal) Row(
                    Modifier.fillMaxWidth().padding(top = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    val date = (state.selectedDate ?: state.timestamp)?.let {
                        Instant.ofEpochMilli(it).atZone(ZoneId.systemDefault()).toLocalDate()
                    }
                    PetuOutlinedPillButton(
                        text = date?.format(DateTimeFormatter.ofPattern("dd/MM/yyyy")) ?: "Change date",
                        onClick = { showDate = true }, enabled = !busy, modifier = Modifier.weight(1f),
                    )
                    PetuPillButton(
                        text = "Save meal", enabled = parsed != null && !busy,
                        modifier = Modifier.weight(1f),
                        onClick = {
                            focus.clearFocus(); keyboard?.hide()
                            parsed?.let { response ->
                                bitmap?.let { viewModel.saveMeal(response, it) } ?: viewModel.saveMeal(response)
                            }
                        },
                    )
                }
            }
        }
        val row: @Composable (Int) -> Unit = { index ->
            val entry = draft!!.rows[index]
            NutrientValueRow(entry.name, entry.text, entry.unit, editing && !busy, onValueChange = { text ->
                updateDraft(draft.copy(rows = draft.rows.mapIndexed { i, value -> if (i == index) value.copy(text = text) else value }))
            })
            if (index != draft.rows.lastIndex) PetuListDivider()
        }
        if (pageScroll) {
            val pinEditFooter = state.isEditingLoggedMeal && editing &&
                configuration.orientation != Configuration.ORIENTATION_LANDSCAPE && configuration.fontScale < 1.4f
            val scrollPage: @Composable (Modifier) -> Unit = { modifier ->
                LazyColumn(state = pageListState, modifier = modifier) {
                    item { header(); if (com.mrperfectlyfine.petu.core.integrations.googlehealth.GoogleHealthConfig.ENABLED) state.mealId?.let { MealGoogleHealthSyncStatus(it) } }
                    if (draft != null) {
                        items(draft.rows.size) { row(it) }
                    } else if (!busy && (state.error != null || loadError != null)) {
                        item {
                            AnalysisErrorState(
                                message = state.error ?: loadError.orEmpty(),
                                imageInput = imageUriToAnalyze != null,
                                onGoBack = onNavigateBack,
                                modifier = Modifier.padding(vertical = 24.dp),
                            )
                        }
                    }
                    if (!pinEditFooter) item { footer() }
                }
            }
            if (pinEditFooter) Column(Modifier.fillMaxSize()) {
                scrollPage(Modifier.weight(1f).fillMaxWidth())
                footer()
            } else scrollPage(Modifier.fillMaxSize())
        } else {
            Column(Modifier.fillMaxSize()) {
                header()
                if (com.mrperfectlyfine.petu.core.integrations.googlehealth.GoogleHealthConfig.ENABLED) state.mealId?.let { MealGoogleHealthSyncStatus(it) }
                if (draft != null) PetuOutlineCard(Modifier.fillMaxWidth().weight(1f), contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp)) {
                    Box(Modifier.fillMaxSize()) {
                        LazyColumn(state = listState, modifier = Modifier.fillMaxSize().padding(end = 10.dp)) {
                            items(draft.rows.size) { row(it) }
                        }
                        NutrientScrollbar(listState, Modifier.align(Alignment.CenterEnd))
                    }
                } else Box(
                    Modifier.weight(1f).fillMaxWidth(),
                    contentAlignment = Alignment.Center,
                ) {
                    when {
                        busy -> CircularProgressIndicator()
                        state.error != null || loadError != null -> AnalysisErrorState(
                            message = state.error ?: loadError.orEmpty(),
                            imageInput = imageUriToAnalyze != null,
                            onGoBack = onNavigateBack,
                        )
                    }
                }
                footer()
            }
        }
        if (busy && draft != null) LinearProgressIndicator(modifier = Modifier.align(Alignment.TopCenter).fillMaxWidth())
    }
}

@Composable
private fun AnalysisErrorState(
    message: String,
    imageInput: Boolean,
    onGoBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val unsupportedPhoto =
        imageInput && message.contains("doesn't support image input", ignoreCase = true)
    val title = when {
        unsupportedPhoto -> "This model handles text, not photos"
        imageInput -> "Couldn't analyze this photo"
        else -> "Couldn't analyze this meal"
    }
    val body = when {
        unsupportedPhoto ->
            "Describe the meal by text or voice instead. If you want photo analysis, select a vision-capable online model in Settings and choose the photo again."
        imageInput ->
            message.ifBlank { "Go back, choose the photo again, or describe the meal by text or voice." }
        else ->
            message.ifBlank { "The analysis didn't finish. Go back and try again." }
    }

    PetuOutlineCard(
        modifier = modifier.fillMaxWidth(),
        contentPadding = PaddingValues(horizontal = 24.dp, vertical = 28.dp),
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.primaryContainer,
            ) {
                Icon(
                    Icons.Default.Info,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.padding(14.dp).size(30.dp),
                )
            }
            Text(
                text = title,
                style = MaterialTheme.typography.titleLarge,
                textAlign = TextAlign.Center,
            )
            Text(
                text = body,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
            PetuPillButton(
                text = if (imageInput) "Use text or voice instead" else "Go back and retry",
                onClick = onGoBack,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

/** One component in read and edit modes: identical fonts, widths, baselines and padding. */
@Composable
private fun NutrientValueRow(name: String, value: String, unit: String, editing: Boolean, onValueChange: (String) -> Unit,
    onFocusChanged: (Boolean) -> Unit = {}) {
    val displayUnit = Nutrients.defaultUnits[name] ?: unit.trim()
    PetuEditableRow(label = "$name ($displayUnit)", value = value, editable = editing,
        isError = editing && parseNutrientAmount(value) == null, keyboardType = KeyboardType.Decimal,
        onValueChange = { if (it.length <= 18) onValueChange(it) }, onFocusChanged = onFocusChanged)
}
@Composable
fun NutrientRow(nutrient: NutrientDetail) = NutrientValueRow(nutrient.name, formatNutrientAmount(nutrient.amount), nutrient.unit, false, {})

/** Used by target editors too. External updates don't reset the cursor during a decimal edit. */
@Composable
fun EditableNutrientRow(nutrient: NutrientDetail, onAmountChange: (Double) -> Unit) {
    var text by rememberSaveable(nutrient.name) { mutableStateOf(formatNutrientAmount(nutrient.amount)) }
    var focused by remember { mutableStateOf(false) }
    LaunchedEffect(nutrient.amount, focused) { if (!focused) text = formatNutrientAmount(nutrient.amount) }
    NutrientValueRow(nutrient.name, text, nutrient.unit, true, { raw ->
        text = raw; parseNutrientAmount(raw)?.let(onAmountChange)
    }, onFocusChanged = { focused = it })
}

@Composable
private fun NutrientScrollbar(state: LazyListState, modifier: Modifier) {
    if (!state.canScrollForward && !state.canScrollBackward) return
    val layout = state.layoutInfo
    val average = layout.visibleItemsInfo.map { it.size }.average().takeIf { it.isFinite() && it > 0 } ?: 55.0
    val total = (average * layout.totalItemsCount).coerceAtLeast(1.0)
    val viewport = (layout.viewportEndOffset - layout.viewportStartOffset).coerceAtLeast(1)
    val fraction = (viewport / total).toFloat().coerceIn(0.08f, 1f)
    val offset = (state.firstVisibleItemIndex * average + state.firstVisibleItemScrollOffset) / (total - viewport).coerceAtLeast(1.0)
    BoxWithConstraints(modifier.fillMaxHeight().width(4.dp).padding(vertical = 6.dp)
        .background(MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f), RoundedCornerShape(2.dp))) {
        val thumb = maxHeight * fraction
        Box(Modifier.offset(y = (maxHeight - thumb) * offset.toFloat().coerceIn(0f, 1f)).width(4.dp).height(thumb)
            .background(MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f), RoundedCornerShape(2.dp)))
    }
}
