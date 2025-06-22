package com.example.petu.domain.repository

import android.graphics.Bitmap
import com.example.petu.data.remote.dto.ParsedNutritionResponse

/**
 * A unified interface for any service that can analyze nutrition,
 * either from an image or from a text description.
 */
interface NutritionAnalyzer {
    /**
     * Analyzes nutrition from a visual source (image).
     */
    suspend fun analyzeNutrition(imageBitmap: Bitmap, prompt: String, modelId: String): Result<ParsedNutritionResponse>

    /**
     * Analyzes nutrition from a textual source (description).
     */
    suspend fun analyzeNutritionFromText(description: String, prompt: String, modelId: String): Result<ParsedNutritionResponse>
}
