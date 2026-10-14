package com.example.petu.feature.nutrition.ui.analysis

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.example.petu.core.backup.BackupStateGate
import com.example.petu.core.designsystem.components.PetuRetryButton
import com.example.petu.core.ui.feedback.ActionFeedback
import com.example.petu.core.ui.mvi.PetuViewModel
import com.example.petu.feature.nutrition.domain.repository.MealLogger
import com.example.petu.feature.nutrition.domain.service.FitbitLogService
import com.example.petu.feature.nutrition.ui.launchNutritionAction
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch

data class MealFitbitStatus(val error: String?, val syncing: Boolean)
data class MealFitbitSyncUiState(val meals: Map<Long, MealFitbitStatus> = emptyMap())

@HiltViewModel
class MealFitbitSyncViewModel @Inject constructor(
    private val meals: MealLogger,
    private val fitbit: FitbitLogService,
    private val gate: BackupStateGate,
    private val feedback: ActionFeedback,
) : PetuViewModel<MealFitbitSyncUiState, Nothing>(MealFitbitSyncUiState()) {
    init {
        viewModelScope.launch {
            combine(meals.getAllMeals(), fitbit.activeAttempts) { stored, active ->
                MealFitbitSyncUiState(stored.mapNotNull { meal ->
                    val syncing = meal.fitbitSyncAttemptId in active
                    if (meal.fitbitSyncError == null && !syncing) null
                    else meal.id to MealFitbitStatus(meal.fitbitSyncError, syncing)
                }.toMap())
            }.collect { next -> setState { next } }
        }
    }

    fun retry(id: Long) {
        if (state.value.meals[id]?.syncing == true) return
        viewModelScope.launchNutritionAction(gate, onRecoveryRequired = feedback::show) {
            val meal = meals.getMealById(id) ?: return@launchNutritionAction
            if (meal.analysisStatus != null || meal.fitbitSyncError == null || meal.fitbitSyncAttemptId in fitbit.activeAttempts.value)
                return@launchNutritionAction
            // Retry only the saved Fitbit payload; never call AI or replay failed work automatically.
            fitbit.logMealToFitbitIfConnected(meal)
        }
    }
}

/** The same durable status/retry appears in Daily Nutrition and saved nutrient details. */
@Composable
fun MealFitbitSyncStatus(mealId: Long, viewModel: MealFitbitSyncViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val status = state.meals[mealId] ?: return
    Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically) {
        if (status.syncing) {
            CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
            Text("Syncing with Fitbit…", style = MaterialTheme.typography.bodySmall)
        } else {
            Text(status.error.orEmpty(), Modifier.weight(1f), style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error)
            PetuRetryButton(onClick = { viewModel.retry(mealId) }, contentDescription = "Retry Fitbit sync")
        }
    }
}
