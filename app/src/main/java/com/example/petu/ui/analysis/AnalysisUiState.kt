import com.example.petu.data.remote.dto.ParsedNutritionResponse

data class AnalysisUiState(
    val isLoading: Boolean = false,
    val analysisResult: ParsedNutritionResponse? = null,
    val error: String? = null,
    val isViewingSavedMeal: Boolean = false, // ADD THIS LINE
    val imageUri: android.net.Uri? = null // Add this to hold the image URI for display
)