package com.example.petu.domain.factory

import com.example.petu.core.di.GeminiAnalyzer
import com.example.petu.core.di.LocalAnalyzer
import com.example.petu.core.di.OpenAiAnalyzer
import com.example.petu.domain.model.AvailableModels
import com.example.petu.domain.repository.NutritionAnalyzer
import javax.inject.Inject

/**
 * This factory is responsible for providing the correct NutritionAnalyzer
 * based on a given model ID. Hilt injects all known analyzer
 * implementations using their qualifiers.
 */
class AnalyzerFactory @Inject constructor(
    @GeminiAnalyzer private val geminiAnalyzer: NutritionAnalyzer,
    @LocalAnalyzer private val localAnalyzer: NutritionAnalyzer,
    @OpenAiAnalyzer private val openAiAnalyzer: NutritionAnalyzer
) {
    fun create(modelId: String): NutritionAnalyzer? {
        // Find the model info from our central list
        val modelInfo = AvailableModels.allModels.find { it.id == modelId }

        return when (modelInfo?.id) {
            // Return the correct, injected implementation based on the ID
            "gemini-1.5-pro", "gemini-2.5-flash", "gemini-2.5-pro" -> geminiAnalyzer
            "gpt-4o", "gpt-5" -> openAiAnalyzer
            // --- Placeholder logic for other models ---
            // For now, these will also default to Gemini to prevent crashes.
            // As you implement them, you will return their specific analyzer instance.
            "chat-gpt-4o", "llama-3", "deepseek-v2" -> {
                println("Warning: Analyzer for ${modelInfo.id} not implemented. Defaulting to Gemini.")
                geminiAnalyzer
            }

            "local-gemma-2b" -> localAnalyzer

            // TODO: Add case for local models once implemented
            // "local-gemma-2b" -> localAnalyzer

            else -> {
                // Default case if the ID is unknown.
                println("Error: Unknown model ID '$modelId'. Defaulting to Gemini.")
                geminiAnalyzer
            }
        }
    }
}