package com.example.petu.domain.repository

import com.example.petu.data.remote.dto.ParsedNutritionResponse

/**
 * An interface for analyzers that derive nutrition data from a text description.
 */
interface TextNutritionAnalyzer {
    suspend fun analyzeNutritionFromText(description: String, prompt: String): Result<ParsedNutritionResponse>
}