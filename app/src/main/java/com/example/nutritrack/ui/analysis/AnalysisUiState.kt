package com.example.nutritrack.ui.analysis

data class AnalysisUiState(
    val isLoading: Boolean = false,
    val analysisResult: String? = null,
    val error: String? = null
)