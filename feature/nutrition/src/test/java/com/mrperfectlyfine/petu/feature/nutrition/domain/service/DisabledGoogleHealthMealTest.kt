package com.mrperfectlyfine.petu.feature.nutrition.domain.service

import com.mrperfectlyfine.petu.core.backup.BackupStateGate
import com.mrperfectlyfine.petu.core.integrations.googlehealth.DisabledGoogleHealthAuthRepository
import com.mrperfectlyfine.petu.core.ui.feedback.ActionFeedback
import com.mrperfectlyfine.petu.feature.nutrition.data.model.LoggedMeal
import com.mrperfectlyfine.petu.feature.nutrition.domain.repository.MealLogger
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.kotlin.*
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29], manifest = Config.NONE)
class DisabledGoogleHealthMealTest {
    @Test fun editingPreviouslyLinkedMealsPreservesReferencesWithoutAdmittingNewSync() = runTest {
        val logger = mock<MealLogger>()
        val feedback = mock<ActionFeedback>()
        val service = GoogleHealthLogService(DisabledGoogleHealthAuthRepository(), logger, feedback,
            BackupStateGate(RuntimeEnvironment.getApplication()))
        val saved = LoggedMeal(id = 7, foodName = "Synthetic linked meal", imageFileName = null,
            timestamp = 0, nutrients = emptyList(),
            googleHealthLogName = "users/synthetic/dataTypes/nutrition-log/dataPoints/1",
            fitbitSyncError = "Previously pending", fitbitSyncAttemptId = "saved-attempt")
        whenever(logger.getMealById(saved.id)).thenReturn(saved)
        val edit = saved.copy(foodName = "Edited meal", fitbitSyncError = null, fitbitSyncAttemptId = null)
        val prepared = prepareMealForGoogleHealthSync(edit, logger, service)
        assertEquals(saved.copy(foodName = "Edited meal"), prepared)
        service.logMealToGoogleHealthIfConnected(prepared)
        verify(logger, never()).updateMeal(any())
        verifyNoInteractions(feedback)
        assertEquals(emptySet<String>(), service.activeAttempts.value)
    }
}
