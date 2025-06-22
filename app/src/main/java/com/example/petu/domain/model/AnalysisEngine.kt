package com.example.petu.domain.model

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
    val description: String,
    val downloadUrl: String? = null, // URL to download the model from
    val fileSizeMb: Int? = null, // Approximate file size in MB
)

// A central list of all models available in the app
object AvailableModels {
    val allModels = listOf(
        // Online Models
        ModelInfo("gemini-2.5-pro", "Gemini 2.5 Pro", AnalysisEngineType.Online, "Smartest but unbelievably slow."),
        ModelInfo("gemini-2.5-flash", "Gemini 2.5 Flash", AnalysisEngineType.Online, "Smart and fast"),
        ModelInfo("gemini-1.5-pro", "Gemini 1.5 Pro", AnalysisEngineType.Online, "SOTA old version but FAST."),
        ModelInfo("gpt-4o", "GPT-4o", AnalysisEngineType.Online, "Advanced multimodal model by OpenAI."),

        // Local Models
        ModelInfo(
            id = "local-gemma-2b",
            displayName = "Gemma 2B",
            type = AnalysisEngineType.Local,
            description = "(Placeholder) Google's powerful small model, runs on-device.",
            // NOTE: This is a placeholder URL for a Gemma 2B-IT model from Hugging Face.
            downloadUrl = "https://huggingface.co/google/gemma-2b-it/resolve/main/model-00001-of-00002.safetensors",
            fileSizeMb = 1400 // Example size in MB (approx. 1.4 GB)
        ),
        ModelInfo(
            id = "local-phi-2",
            displayName = "Phi-2",
            type = AnalysisEngineType.Local,
            description = "(Placeholder) A small, capable model from Microsoft.",
            downloadUrl = null, // No URL yet
            fileSizeMb = 2800 // Example size in MB (approx. 2.8 GB)
        )
    )
}