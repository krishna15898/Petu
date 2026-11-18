package com.mrperfectlyfine.petu.feature.nutrition.ui.saved_meals

import com.mrperfectlyfine.petu.core.backup.BackupStateGate
import androidx.lifecycle.viewModelScope
import com.mrperfectlyfine.petu.core.ui.mvi.PetuViewModel
import com.mrperfectlyfine.petu.feature.nutrition.data.model.LoggedMeal
import com.mrperfectlyfine.petu.feature.nutrition.data.model.SavedMeal
import com.mrperfectlyfine.petu.feature.nutrition.data.model.inputContext
import com.mrperfectlyfine.petu.feature.nutrition.domain.repository.MealLogger
import com.mrperfectlyfine.petu.feature.nutrition.domain.service.GoogleHealthLogService
import com.mrperfectlyfine.petu.feature.nutrition.domain.service.prepareMealForGoogleHealthSync
import dagger.hilt.android.lifecycle.HiltViewModel
import com.mrperfectlyfine.petu.feature.nutrition.ui.launchNutritionAction
import kotlinx.coroutines.launch
import javax.inject.Inject

data class SavedMealsUiState(
    val savedMeals: List<SavedMeal> = emptyList(),
    val selectedIds: Set<Int> = emptySet(),
) {
    val isSelectionMode: Boolean get() = selectedIds.isNotEmpty()
}

sealed interface SavedMealsEffect {
    data object NavigateToLog : SavedMealsEffect
    data class Feedback(val message: String) : SavedMealsEffect
}

@HiltViewModel
class SavedMealsViewModel @Inject constructor(
    private val mealLogger: MealLogger,
    private val fitbitLogService: GoogleHealthLogService,
    private val backupStateGate: BackupStateGate,
) : PetuViewModel<SavedMealsUiState, SavedMealsEffect>(SavedMealsUiState()) {

    init {
        viewModelScope.launch {
            mealLogger.getAllSavedMeals().collect { meals -> setState { copy(savedMeals = meals) } }
        }
    }

    fun logMeal(savedMeal: SavedMeal): String {
        viewModelScope.launchNutritionAction(backupStateGate, onRecoveryRequired = { sendEffect(SavedMealsEffect.Feedback(it)) }) {
            val loggedMeal = LoggedMeal(
                foodName = savedMeal.name,
                nutrients = savedMeal.nutrients,
                timestamp = System.currentTimeMillis(),
                imageFileName = savedMeal.imageUrl,
                originalContext = savedMeal.inputContext(),
            )
            val pending = prepareMealForGoogleHealthSync(loggedMeal, mealLogger, fitbitLogService)
            val insertedId = mealLogger.logMeal(pending)
            fitbitLogService.logMealToGoogleHealthIfConnected(pending.copy(id = insertedId), emitFailureFeedback = false)
            sendEffect(SavedMealsEffect.Feedback("Logged ${savedMeal.name}"))
            sendEffect(SavedMealsEffect.NavigateToLog)
        }
        return savedMeal.name
    }

    fun deleteSavedMeal(savedMeal: SavedMeal) {
        viewModelScope.launchNutritionAction(backupStateGate, onRecoveryRequired = { sendEffect(SavedMealsEffect.Feedback(it)) }) {
            mealLogger.deleteSavedMeal(savedMeal)
            sendEffect(SavedMealsEffect.Feedback("${savedMeal.name} deleted"))
        }
    }

    fun onSelectionStarted(mealId: Int) = setState { copy(selectedIds = selectedIds + mealId) }
    fun onSelectionToggled(mealId: Int) = setState {
        copy(selectedIds = if (mealId in selectedIds) selectedIds - mealId else selectedIds + mealId)
    }
    fun onSelectionCleared() = setState { copy(selectedIds = emptySet()) }

    fun deleteSelectedMeals() {
        val current = state.value
        val toDelete = current.savedMeals.filter { it.id in current.selectedIds }
        viewModelScope.launchNutritionAction(backupStateGate, onRecoveryRequired = { sendEffect(SavedMealsEffect.Feedback(it)) }) {
            backupStateGate.withStableState { toDelete.forEach { mealLogger.deleteSavedMeal(it) } }
            setState { copy(selectedIds = emptySet()) }
            sendEffect(SavedMealsEffect.Feedback("${toDelete.size} favourite meal${if (toDelete.size == 1) "" else "s"} deleted"))
        }
    }
}
