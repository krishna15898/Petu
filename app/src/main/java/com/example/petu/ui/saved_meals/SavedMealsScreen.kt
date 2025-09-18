package com.example.petu.ui.saved_meals

import android.widget.Toast
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import com.example.petu.data.local.model.SavedMeal
import java.io.File

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SavedMealsScreen(
    onNavigateBack: () -> Unit,
    onNavigateToLog: () -> Unit,
    viewModel: SavedMealsViewModel = hiltViewModel()
) {
    val savedMeals by viewModel.savedMeals.collectAsState()
    val context = LocalContext.current

    LaunchedEffect(Unit) {
        viewModel.navigationEvent.collect {
            onNavigateToLog()
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Saved Meals") },
                navigationIcon = {
                    IconButton(onClick = onNavigateBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, "Go back")
                    }
                }
            )
        }
    ) { padding ->
        if (savedMeals.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding),
                contentAlignment = Alignment.Center
            ) {
                Text("No meals saved yet.")
            }
        } else {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                items(savedMeals) { meal ->
                    SavedMealCard(
                        meal = meal,
                        onMealClicked = {
                            val mealName = viewModel.logMeal(meal)
                            Toast.makeText(context, "Logged $mealName successfully", Toast.LENGTH_SHORT).show()
                        }
                    )
                }
            }
        }
    }
}

@Composable
fun SavedMealCard(
    meal: SavedMeal,
    onMealClicked: () -> Unit
) {
    val context = LocalContext.current
    val imageFile = meal.imageUrl?.let { File(context.filesDir, "images/$it") }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onMealClicked() },
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
    ) {
        Column(Modifier.padding(16.dp)) {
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
                        .height(180.dp),
                    contentScale = ContentScale.Crop
                )
                Spacer(Modifier.height(16.dp))
            }

            Text(
                text = meal.name,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold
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