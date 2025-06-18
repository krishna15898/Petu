package com.example.petu.ui.analysis

import android.content.Context
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.net.Uri
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import coil.compose.rememberAsyncImagePainter
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import com.example.petu.core.model.NutrientDetail

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AnalysisScreen(
    imageUriToAnalyze: Uri?, // Can be null now
    onNavigateToLog: () -> Unit,
    onNavigateBack: () -> Unit,
    viewModel: AnalysisViewModel = hiltViewModel()
) {
    val context = LocalContext.current
    val uiState by viewModel.uiState.collectAsState()
    var bitmapToSave by remember { mutableStateOf<Bitmap?>(null) }

    // This effect runs once when the screen is composed with a new image URI
    LaunchedEffect(key1 = imageUriToAnalyze) {
        imageUriToAnalyze?.let { uri ->
            val bitmap = uriToBitmap(context, uri)
            bitmapToSave = bitmap
            bitmap?.let { viewModel.analyzeImage(it, uri) }
        }
    }

    // Listen for navigation events
    LaunchedEffect(Unit) {
        viewModel.navigationEvent.collect {
            onNavigateToLog()
        }
    }

    val imageToShow = uiState.imageUri ?: imageUriToAnalyze

    Scaffold(
        topBar = { TopAppBar(
            title = { Text("Analysis") },
            navigationIcon = {
                IconButton(onClick = onNavigateBack) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, "Go back")
                }
            }
        ) }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            if (imageToShow != null) {
                Image(
                    painter = rememberAsyncImagePainter(imageToShow),
                    contentDescription = "Food image",
                    modifier = Modifier.height(250.dp).fillMaxWidth(),
                    contentScale = ContentScale.Fit
                )
            }
            Spacer(modifier = Modifier.height(16.dp))

            if (uiState.isLoading) {
                CircularProgressIndicator()
                Spacer(modifier = Modifier.height(8.dp))
                Text("Analyzing...")
            }

            uiState.analysisResult?.let { result ->
                Text(text = result.foodName, style = MaterialTheme.typography.headlineSmall)
                Spacer(modifier = Modifier.height(16.dp))
                LazyColumn(modifier = Modifier.weight(1f)) {
                    items(result.nutrients.size) { index ->
                        val nutrient = result.nutrients[index]
                        NutrientRow(nutrient = nutrient)
                        HorizontalDivider()
                    }
                }
            }

            uiState.error?.let { error ->
                Text(text = "Error: $error", color = MaterialTheme.colorScheme.error)
            }

            Spacer(modifier = Modifier.height(16.dp))

            // Show the save button only if it's a new analysis
            if (!uiState.isViewingSavedMeal) {
                Button(
                    onClick = {
                        val result = uiState.analysisResult
                        val image = bitmapToSave
                        if (result != null && image != null) {
                            viewModel.saveMeal(result, image)
                        }
                    },
                    enabled = uiState.analysisResult != null && !uiState.isLoading
                ) {
                    Text("Save Meal")
                }
            }
        }
    }
}

// ... (NutrientRow and uriToBitmap functions remain the same)
@Composable
fun NutrientRow(nutrient: NutrientDetail) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(text = nutrient.name, style = MaterialTheme.typography.bodyLarge)
        Text(text = "${nutrient.amount} ${nutrient.unit}", style = MaterialTheme.typography.bodyMedium)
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