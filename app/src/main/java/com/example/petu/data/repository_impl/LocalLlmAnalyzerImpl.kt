package com.example.petu.data.repository_impl

import android.content.Context
import android.graphics.Bitmap
import com.example.petu.data.remote.dto.ParsedNutritionResponse
import com.example.petu.domain.repository.NutritionAnalyzer
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject

// This is a placeholder implementation.
// It will be filled out with MediaPipe logic later.
class LocalLlmAnalyzerImpl @Inject constructor(
    @ApplicationContext private val context: Context
) : NutritionAnalyzer {

    override suspend fun analyzeNutrition(imageBitmap: Bitmap, prompt: String, modelId: String): Result<ParsedNutritionResponse> {
        // For now, return a failure or a mocked response.
        // This indicates that the local model is not yet functional.
        return Result.failure(NotImplementedError("Local LLM analysis is not yet implemented."))
    }

    override suspend fun analyzeNutritionFromText(
        description: String,
        prompt: String,
        modelId: String
    ): Result<ParsedNutritionResponse> {
        TODO("Not yet implemented")
    }
}