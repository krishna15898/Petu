import com.example.petu.data.remote.dto.ParsedNutritionResponse
import android.net.Uri

data class AnalysisUiState(
    val isLoading: Boolean = false,
    val analysisResult: ParsedNutritionResponse? = null,
    val error: String? = null,
    val isEditingLoggedMeal: Boolean = false,
    val imageUri: Uri? = null,
    val mealId: Long? = null,
    val imageFileName: String? = null,
    val timestamp: Long? = null,
    val fitbitLogId: Long? = null,
    val selectedDate: Long? = null
)
