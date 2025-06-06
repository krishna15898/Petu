package com.example.nutritrack.ui.log

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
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
import com.example.nutritrack.data.local.model.LoggedMeal
import java.io.File
import java.text.SimpleDateFormat
import java.util.*

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LogScreen(
    onNavigateToCapture: () -> Unit,
    viewModel: LogViewModel = hiltViewModel() // This injects the real ViewModel
) {
    // Collect the list of meals from the ViewModel's StateFlow
    val meals by viewModel.loggedMeals.collectAsState()

    Scaffold(
        topBar = { TopAppBar(title = { Text("Meal Log") }) },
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
                    MealCard(meal = meal)
                }
            }
        }
    }
}

@Composable
fun MealCard(meal: LoggedMeal) {
    val context = LocalContext.current
    // We need to implement the ImagePersistor to actually save the image,
    // but this is how we would load it if it were saved.
    val imageFile = File(context.cacheDir, meal.imageFileName) // Note: Using cacheDir for now

    Card(
        modifier = Modifier.fillMaxWidth(),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
    ) {
        Column(Modifier.padding(16.dp)) {
            // This will attempt to load the image.
            // Since we haven't implemented the persistor yet, it might not show,
            // but the code is ready.
            if (imageFile.exists()) {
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

            Text(
                text = meal.foodName,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold
            )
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