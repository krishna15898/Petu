package com.mrperfectlyfine.petu.feature.nutrition.ui.analysis

import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Info
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import com.mrperfectlyfine.petu.feature.nutrition.data.model.LoggedMeal
import com.mrperfectlyfine.petu.core.designsystem.components.PetuPillButton
import com.mrperfectlyfine.petu.core.designsystem.components.PetuOutlinedPillButton
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.mrperfectlyfine.petu.core.backup.BackupStateGate
import com.mrperfectlyfine.petu.core.designsystem.components.PetuRetryButton
import com.mrperfectlyfine.petu.core.ui.feedback.ActionFeedback
import com.mrperfectlyfine.petu.core.ui.mvi.PetuViewModel
import com.mrperfectlyfine.petu.feature.nutrition.domain.repository.MealLogger
import com.mrperfectlyfine.petu.feature.nutrition.domain.service.GoogleHealthLogService
import com.mrperfectlyfine.petu.feature.nutrition.ui.launchNutritionAction
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch

data class MealGoogleHealthStatus(val error: String?, val syncing: Boolean)
data class MealGoogleHealthSyncUiState(val meals: Map<Long, MealGoogleHealthStatus> = emptyMap(), val linked: Boolean = false, val accountId: String? = null, val review: LoggedMeal? = null)

@HiltViewModel
class MealGoogleHealthSyncViewModel @Inject constructor(
    private val meals: MealLogger,
    private val fitbit: GoogleHealthLogService,
    private val gate: BackupStateGate,
    private val feedback: ActionFeedback,
) : PetuViewModel<MealGoogleHealthSyncUiState, Nothing>(MealGoogleHealthSyncUiState()) {
    init {
        viewModelScope.launch {
            combine(meals.getAllMeals(), fitbit.activeAttempts, fitbit.observeUserId()) { stored, active, account ->
                MealGoogleHealthSyncUiState(stored.mapNotNull { meal ->
                    val syncing = meal.fitbitSyncAttemptId in active
                    val needsSync = account != null && meal.analysisStatus == null &&
                        (meal.googleHealthLogName == null || runCatching {
                            com.mrperfectlyfine.petu.core.integrations.googlehealth.HealthFoodResource.owner(meal.googleHealthLogName)
                        }.getOrNull() != account)
                    if (meal.fitbitSyncError == null && meal.fitbitLogId == null && meal.googleHealthWriteState == null && !syncing && !needsSync) null
                    else meal.id to MealGoogleHealthStatus(
                        if (meal.fitbitLogId != null || meal.googleHealthWriteState != null) GoogleHealthLogService.REVIEW_MESSAGE
                        else meal.fitbitSyncError ?: "This meal hasn't synced with Google Health.", syncing)
                }.toMap(), account != null, account)
            }.collect { next -> setState { next.copy(review = review) } }
        }
    }

    fun retry(id: Long) {
        if (state.value.meals[id]?.syncing == true) return
        viewModelScope.launchNutritionAction(gate, onRecoveryRequired = feedback::show) {
            val meal = meals.getMealById(id) ?: return@launchNutritionAction
            if (meal.analysisStatus != null || meal.fitbitSyncAttemptId in fitbit.activeAttempts.value)
                return@launchNutritionAction
            if (meal.fitbitLogId != null || meal.googleHealthWriteState != null) {
                setState { copy(review = meal) }
                return@launchNutritionAction
            }
            // Retry only the saved GoogleHealth payload; never call AI or replay failed work automatically.
            fitbit.logMealToGoogleHealthIfConnected(meal)
        }
    }
    fun dismissReview() = setState { copy(review = null) }
    fun confirmReview() {
        val expected = state.value.review ?: return
        dismissReview()
        viewModelScope.launchNutritionAction(gate, onRecoveryRequired = feedback::show) {
            if (expected.fitbitSyncAttemptId in fitbit.activeAttempts.value || !meals.clearReviewedGoogleHealthSync(expected)) {
                feedback.show("This meal changed. Open its sync details again.")
                return@launchNutritionAction
            }
            meals.getMealById(expected.id)?.let { fitbit.logMealToGoogleHealthIfConnected(it) }
        }
    }
}

/** Detailed error and explicit retry belong in nutrient details, not meal cards. */
@Composable
fun MealGoogleHealthSyncStatus(mealId: Long, viewModel: MealGoogleHealthSyncViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val status = state.meals[mealId] ?: return
    Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically) {
        if (status.syncing) {
            CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
            Text("Syncing with Google Health…", style = MaterialTheme.typography.bodySmall)
        } else {
            Text(status.error.orEmpty(), Modifier.weight(1f), style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error)
            PetuRetryButton(onClick = { viewModel.retry(mealId) }, contentDescription = "Retry Google Health sync")
        }
    }
    if (state.review?.id == mealId) AlertDialog(
        onDismissRequest = viewModel::dismissReview,
        title = { Text("Review Google Health food log") },
        text = { Text("This meal has an old Fitbit link or an upload without confirmation. Check your Google Health food log and remove any existing copy of this meal there before continuing. Petu will then upload the saved meal once.") },
        confirmButton = { PetuPillButton(text = "Checked — sync meal", onClick = viewModel::confirmReview) },
        dismissButton = { PetuOutlinedPillButton(text = "Cancel", onClick = viewModel::dismissReview) },
    )
}

internal enum class GoogleHealthMealBadge { Synced, NotSynced }

internal fun mealGoogleHealthBadge(linked: Boolean, meal: com.mrperfectlyfine.petu.feature.nutrition.data.model.LoggedMeal,
    syncing: Boolean, accountId: String? = null): GoogleHealthMealBadge? = when {
    !linked -> null
    meal.googleHealthLogName != null && accountId != null &&
        runCatching { com.mrperfectlyfine.petu.core.integrations.googlehealth.HealthFoodResource.owner(meal.googleHealthLogName) }.getOrNull() == accountId &&
        meal.googleHealthWriteState == null && meal.fitbitLogId == null && meal.fitbitSyncError == null && !syncing && meal.analysisStatus == null -> GoogleHealthMealBadge.Synced
    else -> GoogleHealthMealBadge.NotSynced
}

/** Small status beside the meal time. Open the meal for details and explicit Retry. */
@Composable
fun MealGoogleHealthBadge(meal: com.mrperfectlyfine.petu.feature.nutrition.data.model.LoggedMeal,
    viewModel: MealGoogleHealthSyncViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val badge = mealGoogleHealthBadge(state.linked, meal, state.meals[meal.id]?.syncing == true, state.accountId) ?: return
    val synced = badge == GoogleHealthMealBadge.Synced
    Icon(
        imageVector = if (synced) Icons.Filled.CheckCircle else Icons.Filled.Info,
        contentDescription = if (synced) "Synced with Google Health" else "Not synced with Google Health",
        tint = if (synced) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
        modifier = Modifier.padding(start = 6.dp).size(16.dp),
    )
}
