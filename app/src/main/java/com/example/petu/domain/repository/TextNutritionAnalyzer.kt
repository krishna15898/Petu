package com.example.petu.domain.repository

import com.example.petu.data.remote.dto.ParsedNutritionResponse

interface TextNutritionAnalyzer {
    // Add modelId as a parameter
    suspend fun analyzeNutritionFromText(description: String, prompt: String, modelId: String): Result<ParsedNutritionResponse>
}