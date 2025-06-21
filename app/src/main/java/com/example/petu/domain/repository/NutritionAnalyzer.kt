package com.example.petu.domain.repository

import android.graphics.Bitmap
import com.example.petu.data.remote.dto.ParsedNutritionResponse

interface NutritionAnalyzer {
    // Add modelId as a parameter
    suspend fun analyzeNutrition(imageBitmap: Bitmap, prompt: String, modelId: String): Result<ParsedNutritionResponse>
}