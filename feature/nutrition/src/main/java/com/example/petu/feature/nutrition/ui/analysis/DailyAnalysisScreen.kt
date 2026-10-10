package com.example.petu.feature.nutrition.ui.analysis

import android.widget.Toast
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.platform.LocalContext
import com.example.petu.core.designsystem.components.PetuActionButton
import com.example.petu.core.designsystem.components.PetuActionStyle

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.example.petu.core.designsystem.components.PetuOutlineCard
import com.example.petu.core.designsystem.components.PetuDatePickerDialog
import com.example.petu.core.designsystem.components.PetuOutlinedPillButton
import com.example.petu.core.designsystem.components.PetuPillButton
import com.example.petu.core.designsystem.components.PetuTopBar
import com.example.petu.core.designsystem.components.SectionLabel
import com.example.petu.core.designsystem.theme.FinanceAccent
import com.example.petu.core.designsystem.theme.PetuBeigeDeep
import com.example.petu.core.designsystem.theme.NutritionAccent
import com.example.petu.core.designsystem.theme.PetuInk
import com.example.petu.core.designsystem.theme.PetuInkMuted
import com.example.petu.core.designsystem.theme.PetuLavender
import com.example.petu.feature.nutrition.data.model.LoggedMeal
import com.example.petu.feature.nutrition.domain.async.NutritionLocalAnalysisScheduler
import java.io.File
import java.text.SimpleDateFormat
import java.time.LocalDate
import com.example.petu.feature.nutrition.ui.nutrition.calorieProgressFraction
import java.time.format.DateTimeFormatter
import java.util.*
import kotlin.math.roundToInt

@Composable
fun DailyAnalysisScreen(
    onNavigateToCapture: (LocalDate) -> Unit,
    onNavigateBack: () -> Unit,
    onNavigateToMealDetail: (Long) -> Unit,
    onNavigateToSettings: () -> Unit,
    viewModel: DailyAnalysisViewModel = hiltViewModel()
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    LaunchedEffect(viewModel) {
        viewModel.feedbackEvent.collect { Toast.makeText(context, it, Toast.LENGTH_LONG).show() }
    }
    var deletingMeal by remember { mutableStateOf<LoggedMeal?>(null) }
    deletingMeal?.let { meal ->
        AlertDialog(
            onDismissRequest = { deletingMeal = null },
            title = { Text("Delete this meal?") },
            text = { Text("This removes ${meal.foodName} and stops any ongoing analysis.") },
            confirmButton = { PetuActionButton(onClick = { deletingMeal = null; viewModel.deleteMeal(meal.id) }, style = PetuActionStyle.Destructive) { Text("Delete") } },
            dismissButton = { PetuActionButton(onClick = { deletingMeal = null }) { Text("Cancel") } },
        )
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        // This Scaffold is nested inside the shell's own Scaffold (persistent bottom
        // nav bar, already navigationBarsPadding()-aware) - reserving system-bar
        // insets again here double-counts space the shell already cleared, showing up
        // as a gap between this screen's content and the shell's bottom bar.
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        // A floating overlay can cover a meal's Retry/Delete controls. A bottom
        // action area keeps the same button placement and reserves list clearance.
        bottomBar = {
            Row(
                Modifier.fillMaxWidth().padding(16.dp),
                horizontalArrangement = Arrangement.End,
            ) {
                FloatingActionButton(
                    onClick = { onNavigateToCapture(uiState.selectedDate) },
                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                ) {
                    Icon(Icons.Default.Add, contentDescription = "Add New Meal")
                }
            }
        },
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(horizontal = 18.dp),
            // Scaffold reserves the bottom action area; keep a small gap below
            // the final meal without counting shell/system insets again.
            contentPadding = PaddingValues(top = 4.dp, bottom = 12.dp),
        ) {
            item {
                PetuTopBar(
                    title = "Daily Nutrition",
                    onNavigateBack = onNavigateBack,
                    actions = {
                        IconButton(onClick = onNavigateToSettings) {
                            Icon(Icons.Filled.Settings, contentDescription = "Nutrition settings")
                        }
                    },
                )
            }

            item { Spacer(modifier = Modifier.height(4.dp)) }

            item {
                DateSelector(
                    selectedDate = uiState.selectedDate,
                    today = uiState.today,
                    loggedDates = uiState.loggedDates,
                    onDateSelected = { viewModel.selectDate(it) }
                )
            }

            item {
                DailySummarySection(totals = uiState.dailyTotals)
            }

            item {
                SectionLabel(
                    text = "Meals for the day",
                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 10.dp)
                )
            }

            if (uiState.mealsForDate.isEmpty()) {
                item {
                    Text(
                        "No meals logged for this day.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = PetuInkMuted,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 40.dp),
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center
                    )
                }
            } else {
                items(uiState.mealsForDate, key = { it.id }) { meal ->
                    MealItem(
                        meal = meal,
                        onClick = { onNavigateToMealDetail(meal.id) },
                        onRetry = { viewModel.retryAnalysis(meal.id) },
                        onDelete = { deletingMeal = meal },
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DateSelector(selectedDate: LocalDate, today: LocalDate, loggedDates: Set<LocalDate>, onDateSelected: (LocalDate) -> Unit) {
    val locale = LocalConfiguration.current.locales[0]
    var pickerInitialEpochDay by rememberSaveable { mutableStateOf<Long?>(null) }
    val yesterday = today.minusDays(1)

    pickerInitialEpochDay?.let { epochDay ->
        PetuDatePickerDialog(
            initialDate = LocalDate.ofEpochDay(epochDay),
            maxDate = yesterday,
            highlightedDates = loggedDates,
            onDismiss = { pickerInitialEpochDay = null },
            onDateSelected = { date ->
                pickerInitialEpochDay = null
                onDateSelected(date)
            },
        )
    }

    FlowRow(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        DateShortcutButton(
            text = "Today",
            selected = selectedDate == today,
            onClick = { onDateSelected(today) },
        )
        DateShortcutButton(
            text = "Yesterday",
            selected = selectedDate == yesterday,
            onClick = { onDateSelected(yesterday) },
        )
        val pastDateSelected = selectedDate.isBefore(yesterday)
        DateShortcutButton(
            text = if (pastDateSelected) {
                selectedDate.format(DateTimeFormatter.ofPattern("MMM d", locale))
            } else {
                "Past date"
            },
            selected = pastDateSelected,
            onClick = {
                pickerInitialEpochDay = (if (selectedDate.isBefore(today)) selectedDate else yesterday).toEpochDay()
            },
        )
    }
}

@Composable
private fun DateShortcutButton(
    text: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    if (selected) {
        PetuPillButton(text = text, onClick = onClick, modifier = modifier)
    } else {
        PetuOutlinedPillButton(text = text, onClick = onClick, modifier = modifier)
    }
}

@Composable
fun DailySummarySection(totals: DailyTotals) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp),
    ) {
        NutrientProgressBar(
            progress = totals.calories.first,
            target = totals.calories.second,
            label = "Calories",
            unit = "kcal",
            color = NutritionAccent,
            prominent = true,
            fillZeroCalorieTarget = true,
        )
        NutrientProgressBar(
            progress = totals.carbs.first,
            target = totals.carbs.second,
            label = "Carbs",
            unit = "g",
            color = FinanceAccent,
        )
        NutrientProgressBar(
            progress = totals.protein.first,
            target = totals.protein.second,
            label = "Protein",
            unit = "g",
            color = PetuLavender,
        )
        NutrientProgressBar(
            progress = totals.fats.first,
            target = totals.fats.second,
            label = "Fats",
            unit = "g",
            color = PetuBeigeDeep,
        )
    }
}

@Composable
fun NutrientProgressBar(
    progress: Float,
    target: Float,
    label: String,
    unit: String,
    color: Color,
    modifier: Modifier = Modifier,
    prominent: Boolean = false,
    fillZeroCalorieTarget: Boolean = false,
) {
    val isOverflow = target > 0f && progress > target
    val baseFraction = if (fillZeroCalorieTarget) calorieProgressFraction(progress, target)
        else if (target > 0f) (progress.coerceAtMost(target) / target).coerceIn(0f, 1f) else 0f
    val overflow = (progress - target).coerceAtLeast(0f)
    val overflowFraction = if (target > 0f) (overflow / target).coerceIn(0f, 1f) else if (overflow > 0f) 1f else 0f
    val overflowColor = lerp(color, Color.Black, 0.32f)

    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.Bottom,
        ) {
            Text(
                text = label,
                style = if (prominent) MaterialTheme.typography.titleMedium else MaterialTheme.typography.bodyMedium,
                color = PetuInk,
            )
            Row(verticalAlignment = Alignment.Bottom) {
                Text(
                    text = "${progress.roundToInt()} / ${target.roundToInt()} $unit",
                    style = MaterialTheme.typography.bodySmall,
                    color = PetuInkMuted,
                    fontWeight = FontWeight.Medium,
                )
                if (isOverflow) {
                    Text(
                        text = " (+${overflow.roundToInt()} over)",
                        style = MaterialTheme.typography.bodySmall,
                        color = overflowColor,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }
        }
        Spacer(Modifier.height(6.dp))
        val barHeight = if (prominent) 14.dp else 10.dp
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(barHeight)
                .clip(RoundedCornerShape(50))
                .background(color.copy(alpha = 0.18f)),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(baseFraction)
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(50))
                    .background(color),
            )
        }
        if (isOverflow) {
            Spacer(Modifier.height(4.dp))
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(4.dp)
                    .clip(RoundedCornerShape(50))
                    .background(overflowColor.copy(alpha = 0.14f)),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(overflowFraction)
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(50))
                        .background(overflowColor),
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MealItem(meal: LoggedMeal, onClick: () -> Unit, onRetry: () -> Unit = {}, onDelete: () -> Unit = {}) {
    val context = LocalContext.current
    val locale = LocalConfiguration.current.locales[0]
    val imageFile = meal.imageFileName
        ?.takeIf { it.isNotBlank() }
        ?.let { File(context.filesDir, "images/$it") }
        ?.takeIf(File::exists)
    val timeFormat = SimpleDateFormat("hh:mm a", locale)

    PetuOutlineCard(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp)
            .clickable(enabled = meal.analysisStatus == null, onClick = onClick),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (imageFile != null) {
                AsyncImage(
                    model = ImageRequest.Builder(context).data(imageFile).crossfade(true).build(),
                    contentDescription = meal.foodName,
                    modifier = Modifier
                        .size(72.dp)
                        .clip(RoundedCornerShape(14.dp)),
                    contentScale = ContentScale.Crop,
                )
                Spacer(Modifier.width(14.dp))
            }
            Column(Modifier.weight(1f)) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = meal.foodName,
                        style = MaterialTheme.typography.headlineSmall,
                        color = PetuInk,
                        modifier = Modifier.weight(1f),
                    )
                    if (meal.analysisStatus != null) IconButton(onClick = onDelete) {
                        Icon(Icons.Filled.Delete, contentDescription = "Delete meal and stop analysis", tint = MaterialTheme.colorScheme.error)
                    }
                }
                Text(
                    text = timeFormat.format(Date(meal.timestamp)),
                    style = MaterialTheme.typography.bodySmall,
                    color = PetuInkMuted,
                )
                Spacer(Modifier.height(10.dp))

                when (meal.analysisStatus) {
                    NutritionLocalAnalysisScheduler.STATUS_PENDING,
                    NutritionLocalAnalysisScheduler.STATUS_RUNNING -> {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                            Spacer(Modifier.width(8.dp))
                            Text(
                                if (meal.analysisStatus == NutritionLocalAnalysisScheduler.STATUS_RUNNING) "Analyzing…" else "Waiting for analysis…",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.primary,
                            )
                        }
                    }
                    NutritionLocalAnalysisScheduler.STATUS_FAILED -> {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                "Analysis failed",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.error,
                                modifier = Modifier.weight(1f),
                            )
                            PetuOutlinedPillButton(text = "Retry", onClick = onRetry, leadingIcon = Icons.Filled.Refresh)
                        }
                        meal.analysisError?.takeIf { it.isNotBlank() }?.let { message ->
                            Text(
                                text = message,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.error,
                                modifier = Modifier.padding(top = 8.dp),
                            )
                        }
                    }
                    else -> {
                        FlowRow(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            val cal = meal.nutrients.find { it.name.equals("Calories", true) }?.amount?.roundToInt() ?: 0
                            val protein = meal.nutrients.find { it.name.equals("Protein", true) }?.amount?.roundToInt() ?: 0
                            val carbs = meal.nutrients.find { it.name.equals("Carbohydrates", true) }?.amount?.roundToInt() ?: 0
                            val fat = meal.nutrients.find { it.name.equals("Fat", true) }?.amount?.roundToInt() ?: 0

                            NutrientDisplay(value = "${cal}kcal", color = NutritionAccent)
                            NutrientDisplay(value = "${carbs}g", color = FinanceAccent)
                            NutrientDisplay(value = "${protein}g", color = PetuLavender)
                            NutrientDisplay(value = "${fat}g", color = PetuBeigeDeep)
                        }
                    }
                }
            }
        }
    }
}

// NEW: Helper composable for displaying individual nutrient info in the meal item
@Composable
fun NutrientDisplay(value: String, color: Color) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(
            imageVector = Icons.Filled.CheckCircle, // Using a simple circle as a placeholder icon
            contentDescription = null, // Decorative
            tint = color,
            modifier = Modifier.size(8.dp)
        )
        Spacer(Modifier.width(4.dp))
        Text(
            text = value,
            maxLines = 1,
            style = MaterialTheme.typography.bodySmall,
            fontWeight = FontWeight.Medium,
            color = PetuInkMuted,
        )
    }
}
