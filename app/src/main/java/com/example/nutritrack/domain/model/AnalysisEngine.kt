package com.example.nutritrack.domain.model

// A sealed class to represent the two main types of engines
sealed class AnalysisEngineType(val displayName: String) {
    data object Online : AnalysisEngineType("Online")
    data object Local : AnalysisEngineType("Local")
}

// A data class to hold information about a specific model
data class ModelInfo(
    val id: String, // e.g., "gemini-1.5-pro", "local-gemma-2b"
    val displayName: String,
    val type: AnalysisEngineType,
    val description: String
)

// A central list of all models available in the app
object AvailableModels {
    val allModels = listOf(
        // Online Models
        ModelInfo("gemini-1.5-pro", "Google Gemini 1.5 Pro", AnalysisEngineType.Online, "Fast and powerful model from Google."),
        ModelInfo("chat-gpt-4o", "OpenAI ChatGPT 4o", AnalysisEngineType.Online, "Advanced multimodal model by OpenAI. (Placeholder)"),
        ModelInfo("llama-3", "Meta Llama 3", AnalysisEngineType.Online, "Powerful open-source model by Meta. (Placeholder)"),
        ModelInfo("deepseek-v2", "DeepSeek V2", AnalysisEngineType.Online, "Strong open-source model. (Placeholder)"),

        // Local Models
        ModelInfo("local-gemma-2b", "Gemma 2B (Local)", AnalysisEngineType.Local, "Google's powerful small model, runs on-device. (Not yet available)"),
        ModelInfo("local-phi-2", "Phi-2 (Local)", AnalysisEngineType.Local, "A small, capable model from Microsoft. (Not yet available)")
    )
}