package com.example.petu.feature.nutrition.ui.analysis

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.example.petu.core.designsystem.components.PetuOutlineCard
import com.example.petu.core.designsystem.components.PetuPillButton
import com.example.petu.core.designsystem.components.PetuTopBar
import com.example.petu.core.designsystem.components.SectionLabel
import com.example.petu.core.designsystem.theme.FinanceAccent
import com.example.petu.core.designsystem.theme.InstrumentSerif
import com.example.petu.core.designsystem.theme.NotesOnContainer
import com.example.petu.core.designsystem.theme.NutritionAccent
import com.example.petu.core.designsystem.theme.PetuCream
import com.example.petu.core.designsystem.theme.PetuInk
import com.example.petu.core.designsystem.theme.PetuInkMuted
import com.example.petu.core.designsystem.theme.TodoAccent
import com.example.petu.feature.nutrition.data.model.LoggedMeal
import java.io.File
import java.text.SimpleDateFormat
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.*
import kotlin.math.roundToInt

@Composable
fun DailyAnalysisScreen(
    onNavigateToCapture: () -> Unit,
    onNavigateBack: () -> Unit,
    onNavigateToMealDetail: (Long) -> Unit,
    onNavigateToSettings: () -> Unit,
    viewModel: DailyAnalysisViewModel = hiltViewModel()
) {
    val uiState by viewModel.uiState.collectAsState()

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        // This Scaffold is nested inside the shell's own Scaffold (persistent bottom
        // nav bar, already navigationBarsPadding()-aware) - reserving system-bar
        // insets again here double-counts space the shell already cleared, showing up
        // as a gap between this screen's content and the shell's bottom bar.
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        floatingActionButton = {
            FloatingActionButton(
                onClick = onNavigateToCapture,
                containerColor = PetuInk,
                contentColor = PetuCream,
            ) {
                Icon(Icons.Default.Add, contentDescription = "Add New Meal")
            }
        },
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(horizontal = 18.dp),
            // Scaffold's own `padding` already reserves clearance for the FAB - this
            // only needs a little extra breathing room below the last item, not a
            // second manual reservation on top of it.
            contentPadding = PaddingValues(top = 14.dp, bottom = 16.dp),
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
                items(uiState.mealsForDate) { meal ->
                    MealItem(
                        meal = meal,
                        onClick = { onNavigateToMealDetail(meal.id) }
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DateSelector(selectedDate: LocalDate, onDateSelected: (LocalDate) -> Unit) {
    var showDatePicker by remember { mutableStateOf(false) }

    if (showDatePicker) {
        val datePickerState = rememberDatePickerState(
            initialSelectedDateMillis = selectedDate.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli(),
        )
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(onClick = {
                    showDatePicker = false
                    datePickerState.selectedDateMillis?.let { millis ->
                        onDateSelected(Instant.ofEpochMilli(millis).atZone(ZoneOffset.UTC).toLocalDate())
                    }
                }) { Text("OK") }
            },
            dismissButton = { TextButton(onClick = { showDatePicker = false }) { Text("Cancel") } },
        ) {
            DatePicker(state = datePickerState)
        }
    }

    val formatter = DateTimeFormatter.ofPattern("EEE, dd MMM", Locale.getDefault())
    val label = if (selectedDate == LocalDate.now()) "Today" else selectedDate.format(formatter)
    PetuPillButton(text = label, onClick = { showDatePicker = true })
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
            color = TodoAccent,
        )
        NutrientProgressBar(
            progress = totals.fats.first,
            target = totals.fats.second,
            label = "Fats",
            unit = "g",
            color = NotesOnContainer,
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
) {
    val isOverflow = progress > target
    val fraction = if (target > 0) (progress / target).coerceIn(0f, 1f) else 0f
    val overflowColor = Color(0xFFCC4B4B)
    val barColor = if (isOverflow) overflowColor else color

    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.Bottom,
        ) {
            Text(
                text = label,
                fontFamily = if (prominent) InstrumentSerif else null,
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
                        text = " (+${(progress - target).roundToInt()} over)",
                        style = MaterialTheme.typography.bodySmall,
                        color = overflowColor,
                        fontWeight = FontWeight.Medium,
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
                .background(color.copy(alpha = 0.2f))
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(if (isOverflow) 1f else fraction)
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(50))
                    .background(barColor)
            )
        }
    }
}

@Composable
fun MealItem(meal: LoggedMeal, onClick: () -> Unit) {
    val context = LocalContext.current
    val imageFile = File(context.filesDir, "images/${meal.imageFileName}")
    val timeFormat = SimpleDateFormat("hh:mm a", Locale.getDefault())

    PetuOutlineCard(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp)
            .clickable(onClick = onClick),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            AsyncImage(
                model = ImageRequest.Builder(context).data(imageFile).crossfade(true).build(),
                contentDescription = meal.foodName,
                modifier = Modifier
                    .size(72.dp)
                    .clip(RoundedCornerShape(14.dp)),
                contentScale = ContentScale.Crop
            )
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    text = meal.foodName,
                    fontFamily = InstrumentSerif,
                    style = MaterialTheme.typography.headlineSmall,
                    color = PetuInk,
                )
                Text(
                    text = timeFormat.format(Date(meal.timestamp)),
                    style = MaterialTheme.typography.bodySmall,
                    color = PetuInkMuted,
                )
                Spacer(Modifier.height(10.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    val cal = meal.nutrients.find { it.name.equals("Calories", true) }?.amount?.roundToInt() ?: 0
                    val protein = meal.nutrients.find { it.name.equals("Protein", true) }?.amount?.roundToInt() ?: 0
                    val carbs = meal.nutrients.find { it.name.equals("Carbohydrates", true) }?.amount?.roundToInt() ?: 0
                    val fat = meal.nutrients.find { it.name.equals("Fat", true) }?.amount?.roundToInt() ?: 0

                    NutrientDisplay(value = "${cal}kcal", color = NutritionAccent)
                    NutrientDisplay(value = "${carbs}g", color = FinanceAccent)
                    NutrientDisplay(value = "${protein}g", color = TodoAccent)
                    NutrientDisplay(value = "${fat}g", color = NotesOnContainer)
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
            style = MaterialTheme.typography.bodySmall,
            fontWeight = FontWeight.Medium,
            color = PetuInkMuted,
        )
    }
}
