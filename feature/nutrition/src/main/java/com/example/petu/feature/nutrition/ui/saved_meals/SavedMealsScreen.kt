package com.example.petu.feature.nutrition.ui.saved_meals

import android.widget.Toast
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.example.petu.core.designsystem.components.PetuOutlineCard
import com.example.petu.core.designsystem.components.PetuTopBar
import com.example.petu.core.designsystem.theme.InstrumentSerif
import com.example.petu.core.designsystem.theme.PetuInk
import com.example.petu.core.designsystem.theme.PetuInkMuted
import com.example.petu.core.ui.mvi.CollectEffects
import com.example.petu.feature.nutrition.data.model.SavedMeal
import java.io.File

@Composable
fun SavedMealsScreen(
    onNavigateBack: () -> Unit,
    onNavigateToLog: () -> Unit,
    onNavigateToAnalysis: (SavedMeal) -> Unit,
    viewModel: SavedMealsViewModel = hiltViewModel()
) {
    val uiState by viewModel.state.collectAsState()
    val savedMeals = uiState.savedMeals
    val context = LocalContext.current
    var showLogConfirmationDialog by remember { mutableStateOf(false) }
    var showDeleteConfirmationDialog by remember { mutableStateOf(false) }
    var selectedMeal by remember { mutableStateOf<SavedMeal?>(null) }

    CollectEffects(viewModel) { effect ->
        when (effect) {
            SavedMealsEffect.NavigateToLog -> onNavigateToLog()
        }
    }

    if (showLogConfirmationDialog) {
        AlertDialog(
            onDismissRequest = { showLogConfirmationDialog = false },
            title = { Text("Log Meal") },
            text = { Text("Are you sure you want to log this meal?") },
            confirmButton = {
                Button(
                    onClick = {
                        selectedMeal?.let {
                            val mealName = viewModel.logMeal(it)
                            Toast.makeText(context, "Logged $mealName successfully", Toast.LENGTH_SHORT).show()
                        }
                        showLogConfirmationDialog = false
                    }
                ) {
                    Text("Log")
                }
            },
            dismissButton = {
                TextButton(onClick = { showLogConfirmationDialog = false }) {
                    Text("Cancel")
                }
            }
        )
    }

    if (showDeleteConfirmationDialog) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirmationDialog = false },
            title = { Text("Delete Meal") },
            text = { Text("Are you sure you want to permanently delete this saved meal?") },
            confirmButton = {
                Button(
                    onClick = {
                        selectedMeal?.let {
                            viewModel.deleteSavedMeal(it)
                            Toast.makeText(context, "${it.name} deleted", Toast.LENGTH_SHORT).show()
                        }
                        showDeleteConfirmationDialog = false
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                ) {
                    Text("Yes, Delete")
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirmationDialog = false }) {
                    Text("Cancel")
                }
            }
        )
    }

    Scaffold(containerColor = MaterialTheme.colorScheme.background) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(horizontal = 18.dp)
                .padding(top = 14.dp),
        ) {
            PetuTopBar(title = "Saved Meals", onNavigateBack = onNavigateBack)

            // weight(1f), not fillMaxSize(), on both branches below - this content is a
            // later child in a non-scrolling Column that already has the topbar above
            // it; fillMaxSize() would claim the full column height regardless, pushing
            // content past the Column's actual bounds instead of sharing the remaining
            // space correctly.
            if (savedMeals.isEmpty()) {
                Box(modifier = Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                    Text("No meals saved yet.", style = MaterialTheme.typography.bodyMedium, color = PetuInkMuted)
                }
            } else {
                LazyColumn(
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(top = 8.dp, bottom = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    items(savedMeals) { meal ->
                        SavedMealCard(
                            meal = meal,
                            onMealClicked = {
                                onNavigateToAnalysis(meal)
                            },
                            onDeleteClicked = {
                                selectedMeal = meal
                                showDeleteConfirmationDialog = true
                            }
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun SavedMealCard(
    meal: SavedMeal,
    onMealClicked: () -> Unit,
    onDeleteClicked: () -> Unit
) {
    val context = LocalContext.current
    val imageFile = meal.imageUrl?.let { File(context.filesDir, "images/$it") }

    PetuOutlineCard(modifier = Modifier.fillMaxWidth().clickable { onMealClicked() }) {
        if (imageFile?.exists() == true) {
            AsyncImage(
                model = ImageRequest
                    .Builder(context)
                    .data(imageFile)
                    .crossfade(true)
                    .build(),
                contentDescription = meal.name,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(180.dp)
                    .clip(RoundedCornerShape(16.dp)),
                contentScale = ContentScale.Crop
            )
            Spacer(Modifier.height(14.dp))
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = meal.name,
                fontFamily = InstrumentSerif,
                style = MaterialTheme.typography.headlineSmall,
                color = PetuInk,
                modifier = Modifier.weight(1f),
            )
            IconButton(onClick = onDeleteClicked) {
                Icon(
                    imageVector = Icons.Default.Delete,
                    contentDescription = "Delete Saved Meal",
                    tint = MaterialTheme.colorScheme.error
                )
            }
        }

        val calories = meal.nutrients.find { it.name.equals("Calories", ignoreCase = true) || it.name.contains("kcal") }
        if (calories != null) {
            Text(
                text = "${calories.amount.toInt()} ${calories.unit}",
                fontFamily = InstrumentSerif,
                style = MaterialTheme.typography.headlineSmall,
                color = PetuInk,
                modifier = Modifier.padding(top = 10.dp),
            )
        }
    }
}
