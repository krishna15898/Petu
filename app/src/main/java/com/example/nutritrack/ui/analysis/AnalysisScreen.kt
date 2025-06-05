package com.example.nutritrack.ui.analysis

import android.net.Uri
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import coil.compose.rememberAsyncImagePainter

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AnalysisScreen(
    imageUri: Uri, // Receive the Uri
    onNavigateToLog: () -> Unit
) {
    Scaffold(
        topBar = { TopAppBar(title = { Text("Analysis") }) }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(16.dp), // Add some padding
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Display the captured image
            Image(
                painter = rememberAsyncImagePainter(imageUri),
                contentDescription = "Captured food image",
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f), // Take up available space
                contentScale = ContentScale.Fit
            )
            Spacer(modifier = Modifier.height(16.dp))
            Text("Analysis will appear here...", style = MaterialTheme.typography.bodyLarge)
            Spacer(modifier = Modifier.height(16.dp))
            Button(onClick = onNavigateToLog) {
                Text("Save Meal (Simulated)")
            }
        }
    }
}