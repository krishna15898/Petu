package com.example.petu.feature.nutrition.ui.analysis

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.example.petu.core.designsystem.components.PetuOutlineCard
import com.example.petu.core.designsystem.components.PetuTopBar
import com.example.petu.core.designsystem.components.SectionLabel
import com.example.petu.core.designsystem.theme.FinanceAccent
import com.example.petu.core.designsystem.theme.InstrumentSerif
import com.example.petu.core.designsystem.theme.NotesOnContainer
import com.example.petu.core.designsystem.theme.NutritionAccent
import com.example.petu.core.designsystem.theme.PetuCream
import com.example.petu.core.designsystem.theme.PetuInk
import com.example.petu.core.designsystem.theme.PetuInkMuted
import com.example.petu.core.designsystem.theme.PetuLavenderContainer
import com.example.petu.core.designsystem.theme.PetuLavenderDeep
import com.example.petu.core.designsystem.theme.TodoAccent
import com.example.petu.feature.nutrition.data.model.LoggedMeal
import java.io.File
import java.text.SimpleDateFormat
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.*
import kotlin.math.roundToInt

@Composable
fun DailyAnalysisScreen(
    onNavigateToCapture: () -> Unit,
    onNavigateBack: () -> Unit,
    onNavigateToMealDetail: (Long) -> Unit,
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
            item { PetuTopBar(title = "Daily Nutrition", onNavigateBack = onNavigateBack) }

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

@Composable
fun DateSelector(selectedDate: LocalDate, onDateSelected: (LocalDate) -> Unit) {
    // 1. The list of dates is now correctly created as List<LocalDate>
    val dates = remember { (0..30).map { LocalDate.now().minusDays(it.toLong()) } }
    // This helps ensure the selected date is visible when the list first appears
    val listState = rememberLazyListState(initialFirstVisibleItemIndex = dates.indexOf(selectedDate).coerceAtLeast(0))

    LazyRow(
        state = listState,
        modifier = Modifier.fillMaxWidth(),
        contentPadding = PaddingValues(horizontal = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        items(dates) { date ->
            // 2. With LocalDate, checking for selection or if it's today is a simple, direct comparison.
            val isSelected = (date == selectedDate)
            val isToday = (date == LocalDate.now())

            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(100))
                    .background(if (isSelected) PetuLavenderContainer else PetuCream)
                    .clickable { onDateSelected(date) } // Correctly passes the LocalDate object
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                contentAlignment = Alignment.Center
            ) {
                val formatter = DateTimeFormatter.ofPattern("EEE, dd MMM", Locale.getDefault())
                Text(
                    // 3. The text correctly shows "Today" for the current date.
                    text = if (isToday) "Today" else date.format(formatter),
                    style = MaterialTheme.typography.labelLarge,
                    color = if (isSelected) PetuLavenderDeep else PetuInkMuted,
                )
            }
        }
    }
}

@Composable
fun DailySummarySection(totals: DailyTotals) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        NutrientProgressCircle(
            progress = totals.calories.first,
            target = totals.calories.second,
            label = "Calories",
            unit = "kcal",
            color = NutritionAccent,
            size = 180.dp
        )
        Spacer(Modifier.height(24.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceAround
        ) {
            NutrientProgressCircle(
                progress = totals.carbs.first,
                target = totals.carbs.second,
                label = "Carbs",
                unit = "g",
                color = FinanceAccent,
            )
            NutrientProgressCircle(
                progress = totals.protein.first,
                target = totals.protein.second,
                label = "Protein",
                unit = "g",
                color = TodoAccent,
            )
            NutrientProgressCircle(
                progress = totals.fats.first,
                target = totals.fats.second,
                label = "Fats",
                unit = "g",
                color = NotesOnContainer,
            )
        }
    }
}

@Composable
fun NutrientProgressCircle(
    progress: Float,
    target: Float,
    label: String,
    unit: String,
    color: Color,
    size: androidx.compose.ui.unit.Dp = 100.dp
) {
    val isOverflow = progress > target
    val progressAngle = if (target > 0) 360f * (progress / target).coerceAtMost(1f) else 0f

    // Calculate overflow angle based on the overflow amount relative to the target
    val overflowAngle = if (isOverflow && target > 0) {
        360f * ((progress - target) / target)
    } else {
        0f
    }

    val strokeWidth = 8.dp
    val overflowBrush = Brush.radialGradient(
        colors = listOf(Color(0xFFFFB8B8), Color(0xFFFF6B6B)),
    )
    val surfaceColor = MaterialTheme.colorScheme.surface

    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            modifier = Modifier.size(size),
            contentAlignment = Alignment.Center
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val strokeWidthPx = strokeWidth.toPx()

                // When overflowing, draw the red gradient segment *inside* the circle
                if (isOverflow) {
                    // Draw the filled pie slice for the overflow amount
                    drawArc(
                        brush = overflowBrush,
                        startAngle = -90f,
                        sweepAngle = overflowAngle.coerceAtMost(360f), // Cap overflow visual at 360
                        useCenter = true
                    )
                    // "Cut out" the center to leave only a filled ring segment,
                    // revealing the composable's background.
                    drawCircle(
                        color = surfaceColor,
                        radius = (this.size.width / 2) - strokeWidthPx
                    )
                }

                // Draw the grey background track for the ring
                drawArc(
                    color = color.copy(alpha = 0.2f),
                    startAngle = -90f,
                    sweepAngle = 360f,
                    useCenter = false,
                    style = Stroke(width = strokeWidthPx, cap = StrokeCap.Round)
                )

                // Draw the main progress ring
                drawArc(
                    color = color,
                    startAngle = -90f,
                    sweepAngle = progressAngle,
                    useCenter = false,
                    style = Stroke(width = strokeWidthPx, cap = StrokeCap.Round)
                )
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = "${progress.roundToInt()}",
                    fontFamily = InstrumentSerif,
                    fontSize = if (size > 120.dp) 32.sp else 18.sp,
                    color = PetuInk,
                )
                Text(
                    text = "/ ${target.roundToInt()} $unit",
                    fontSize = if (size > 120.dp) 14.sp else 11.sp,
                    color = PetuInkMuted,
                    fontWeight = FontWeight.Medium
                )
                if (isOverflow) {
                    Text(
                        text = "+${(progress - target).roundToInt()} $unit",
                        fontSize = if (size > 120.dp) 14.sp else 10.sp,
                        color = Color(0xFFCC4B4B),
                        fontWeight = FontWeight.Medium
                    )
                }
            }
        }
        Spacer(Modifier.height(6.dp))
        Text(text = label, style = MaterialTheme.typography.labelMedium, color = PetuInkMuted)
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
