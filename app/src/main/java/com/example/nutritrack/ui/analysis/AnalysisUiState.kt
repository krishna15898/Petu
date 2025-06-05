import com.example.nutritrack.data.remote.dto.ParsedNutritionResponse // Import the new class

data class AnalysisUiState(
    val isLoading: Boolean = false,
    val analysisResult: ParsedNutritionResponse? = null, // Update this line
    val error: String? = null
)