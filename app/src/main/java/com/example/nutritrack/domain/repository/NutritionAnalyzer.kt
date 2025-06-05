package com.example.nutritrack.domain.repository

import android.graphics.Bitmap
import com.example.nutritrack.data.remote.dto.ParsedNutritionResponse // Import the new class

interface NutritionAnalyzer {
    // Update the return type here
    suspend fun analyzeNutrition(imageBitmap: Bitmap, prompt: String): Result<ParsedNutritionResponse>
}