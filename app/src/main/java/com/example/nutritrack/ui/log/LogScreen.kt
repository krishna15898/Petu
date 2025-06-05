package com.example.nutritrack.ui.log

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LogScreen(
    onNavigateToCapture: () -> Unit
) {
    Scaffold(
        topBar = { TopAppBar(title = { Text("Meal Log") }) },
        floatingActionButton = {
            FloatingActionButton(onClick = onNavigateToCapture) {
                // In a real app, this would be an Add icon
                Text("Add New")
            }
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            item {
                Text("Placeholder Meal 1", style = MaterialTheme.typography.bodyLarge)
            }
            item {
                Text("Placeholder Meal 2", style = MaterialTheme.typography.bodyLarge)
            }
            item {
                Text("Placeholder Meal 3", style = MaterialTheme.typography.bodyLarge)
            }
        }
    }
}

@Preview
@Composable
fun LogScreenPreview() {
    LogScreen(onNavigateToCapture = {})
}
