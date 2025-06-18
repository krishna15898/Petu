package com.example.petu.domain.repository

import android.graphics.Bitmap
import com.example.petu.data.remote.dto.ParsedNutritionResponse // Import the new class

interface NutritionAnalyzer {
    // Update the return type here
    suspend fun analyzeNutrition(imageBitmap: Bitmap, prompt: String): Result<ParsedNutritionResponse>
}