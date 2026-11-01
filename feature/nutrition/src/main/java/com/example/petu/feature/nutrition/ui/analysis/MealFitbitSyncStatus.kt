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
data class MealFitbitSyncUiState(val meals: Map<Long, MealFitbitStatus> = emptyMap(), val linked: Boolean = false)

@HiltViewModel
class MealFitbitSyncViewModel @Inject constructor(
    private val meals: MealLogger,
    private val fitbit: FitbitLogService,
    private val gate: BackupStateGate,
    private val feedback: ActionFeedback,
) : PetuViewModel<MealFitbitSyncUiState, Nothing>(MealFitbitSyncUiState()) {
    init {
        viewModelScope.launch {
            combine(meals.getAllMeals(), fitbit.activeAttempts, fitbit.observeLinked()) { stored, active, linked ->
                MealFitbitSyncUiState(stored.mapNotNull { meal ->
                    val syncing = meal.fitbitSyncAttemptId in active
                    if (meal.fitbitSyncError == null && !syncing) null
                    else meal.id to MealFitbitStatus(meal.fitbitSyncError, syncing)
                }.toMap(), linked)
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

/** Detailed error and explicit retry belong in nutrient details, not meal cards. */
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

internal enum class FitbitMealBadge { Synced, NotSynced }

internal fun mealFitbitBadge(linked: Boolean, meal: com.example.petu.feature.nutrition.data.model.LoggedMeal,
    syncing: Boolean): FitbitMealBadge? = when {
    !linked -> null
    meal.fitbitLogId != null && meal.fitbitSyncError == null && !syncing && meal.analysisStatus == null -> FitbitMealBadge.Synced
    else -> FitbitMealBadge.NotSynced
}

/** Small status beside the meal time. Open the meal for details and explicit Retry. */
@Composable
fun MealFitbitBadge(meal: com.example.petu.feature.nutrition.data.model.LoggedMeal,
    viewModel: MealFitbitSyncViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val badge = mealFitbitBadge(state.linked, meal, state.meals[meal.id]?.syncing == true) ?: return
    Icon(
        painter = androidx.compose.ui.res.painterResource(com.example.petu.core.integrations.fitbit.R.drawable.ic_fitbit),
        contentDescription = if (badge == FitbitMealBadge.Synced) "Synced with Fitbit" else "Not synced with Fitbit",
        tint = if (badge == FitbitMealBadge.Synced) androidx.compose.ui.graphics.Color(0xFF00B0B9) else MaterialTheme.colorScheme.error,
        modifier = Modifier.padding(start = 6.dp).size(16.dp),
    )
}
