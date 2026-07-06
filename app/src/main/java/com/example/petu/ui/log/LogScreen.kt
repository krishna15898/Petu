package com.example.petu.ui.log

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.example.petu.data.local.model.LoggedMeal
import com.example.petu.data.local.model.SavedMeal
import com.example.petu.ui.saved_meals.SavedMealsViewModel
import java.io.File
import java.text.SimpleDateFormat
import java.util.*

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LogScreen(
    onNavigateToCapture: () -> Unit,
    onNavigateToSavedMeals: () -> Unit,
    onNavigateBack: () -> Unit,
    viewModel: LogViewModel = hiltViewModel(),
    savedMealsViewModel: SavedMealsViewModel = hiltViewModel()
) {
    // Collect the list of meals from the ViewModel's StateFlow
    val uiState by viewModel.state.collectAsState()
    val meals = uiState.loggedMeals

    Scaffold(
        topBar = { TopAppBar(
            title = { Text("Meal Log") },
            navigationIcon = {
                IconButton(onClick = onNavigateBack) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, "Go back")
                }
            },
            actions = {
                IconButton(onClick = onNavigateToSavedMeals) {
                    Icon(Icons.Default.Bookmark, contentDescription = "Saved Meals")
                }
            }
        ) },
        floatingActionButton = {
            FloatingActionButton(onClick = onNavigateToCapture) {
                Icon(Icons.Default.Add, contentDescription = "Add New Meal")
            }
        }
    ) { padding ->
        if (meals.isEmpty()) {
            // Show a message if the log is empty
            Box(
                modifier = Modifier.fillMaxSize().padding(padding),
                contentAlignment = Alignment.Center
            ) {
                Text("No meals logged yet. Tap '+' to add one!")
            }
        } else {
            // Display the list of real meals
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                items(meals) { meal ->
                    MealCard(meal = meal, onSaveMeal = {
                        val savedMeal = SavedMeal(
                            name = meal.foodName,
                            imageUrl = meal.imageFileName,
                            nutrients = meal.nutrients,
                            calories = meal.nutrients.find { it.name.equals("calories", true) }?.amount ?: 0.0,
                            protein = meal.nutrients.find { it.name.equals("protein", true) }?.amount ?: 0.0,
                            carbs = meal.nutrients.find { it.name.equals("carbohydrates", true) }?.amount ?: 0.0,
                            fat = meal.nutrients.find { it.name.equals("fat", true) }?.amount ?: 0.0,
                        )
                    })
                }
            }
        }
    }
}

@Composable
fun MealCard(meal: LoggedMeal, onSaveMeal: () -> Unit) {
    val context = LocalContext.current
    val imageFile = meal.imageFileName?.let { File(context.filesDir, "images/$it") }

    Card(
        modifier = Modifier.fillMaxWidth(),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
    ) {
        Column(Modifier.padding(16.dp)) {
            if (imageFile?.exists() == true) {
                AsyncImage(
                    model = ImageRequest.Builder(context)
                        .data(imageFile)
                        .crossfade(true)
                        .build(),
                    contentDescription = meal.foodName,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(180.dp),
                    contentScale = ContentScale.Crop
                )
                Spacer(Modifier.height(16.dp))
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = meal.foodName,
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f)
                )
                IconButton(onClick = onSaveMeal) {
                    Icon(Icons.Default.Bookmark, contentDescription = "Save Meal")
                }
            }
            Spacer(Modifier.height(4.dp))
            Text(
                text = SimpleDateFormat("EEE, dd MMM yyyy, hh:mm a", Locale.getDefault()).format(Date(meal.timestamp)),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(12.dp))

            val calories = meal.nutrients.find { it.name.equals("Calories", ignoreCase = true) || it.name.contains("kcal") }
            if (calories != null) {
                Text(
                    text = "${calories.amount.toInt()} ${calories.unit}",
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.Medium
                )
            }
        }
    }
}