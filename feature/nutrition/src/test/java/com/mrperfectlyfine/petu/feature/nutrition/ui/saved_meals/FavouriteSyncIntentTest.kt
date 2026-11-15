package com.mrperfectlyfine.petu.feature.nutrition.ui.saved_meals

import androidx.lifecycle.ViewModelStore
import androidx.room.Room
import com.mrperfectlyfine.petu.core.integrations.googlehealth.GoogleHealthAuthRepository
import com.mrperfectlyfine.petu.core.ui.feedback.ActionFeedback
import kotlinx.coroutines.launch
import com.mrperfectlyfine.petu.core.backup.BackupStateGate
import com.mrperfectlyfine.petu.feature.nutrition.data.db.AppDatabase
import com.mrperfectlyfine.petu.feature.nutrition.data.model.LoggedMeal
import com.mrperfectlyfine.petu.feature.nutrition.data.model.SavedMeal
import com.mrperfectlyfine.petu.feature.nutrition.data.repository.RoomMealLoggerImpl
import com.mrperfectlyfine.petu.feature.nutrition.domain.model.NutrientDetail
import com.mrperfectlyfine.petu.feature.nutrition.domain.service.GoogleHealthLogService
import java.util.UUID
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.take
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.kotlin.*
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29], manifest = Config.NONE)
class FavouriteSyncIntentTest {
    private val models = ViewModelStore()
    @Before fun prepare() { Dispatchers.setMain(UnconfinedTestDispatcher()) }
    @After fun close() { models.clear(); Dispatchers.resetMain() }

    @Test fun connectedFavouriteKeepsPendingSyncAcrossCancellationAndReopen() = persistsBeforeSync(true)
    @Test fun disconnectedFavouriteLogsLocallyWithoutAPendingGoogleHealthError() = persistsBeforeSync(false)

    @Test fun rejectedFavouriteReportsLocalSuccessWithoutGoogleHealthPopupThenNavigates() = runTest {
        val context = RuntimeEnvironment.getApplication()
        val name = "owned-favourite-outcome-${UUID.randomUUID()}"
        val db = Room.databaseBuilder(context, AppDatabase::class.java, name).allowMainThreadQueries().build()
        try {
            val gate = BackupStateGate(context)
            val meals = RoomMealLoggerImpl(db.loggedMealDao(), db.savedMealDao(), mock(), gate)
            val remote = mock<GoogleHealthAuthRepository>()
            whenever(remote.getAccessToken()).thenReturn("synthetic-token"); whenever(remote.observeLinked()).thenReturn(kotlinx.coroutines.flow.flowOf(true)); whenever(remote.observeUserId()).thenReturn(kotlinx.coroutines.flow.flowOf("test-user"))
            doSuspendableAnswer { Result.failure<String>(java.io.IOException("synthetic rejection")) }
                .whenever(remote).logFood(any())
            val feedback = ActionFeedback()
            val globalMessages = mutableListOf<String>()
            backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
                feedback.messages.toList(globalMessages)
            }
            val fitbit = GoogleHealthLogService(remote, meals, feedback, gate)
            val vm = SavedMealsViewModel(meals, fitbit, gate); models.put("outcome", vm)
            val favourite = SavedMeal(4, "Two eggs", null,
                listOf(NutrientDetail("Calories", 150.0, "kcal")), 150.0, 12.0, 0.0, 10.0)
            vm.logMeal(favourite)
            assertEquals(listOf(
                SavedMealsEffect.Feedback("Logged Two eggs"),
                SavedMealsEffect.NavigateToLog,
            ), vm.effects.take(2).toList())
            val saved = meals.getAllMeals().first().single()
            assertEquals(favourite.name, saved.foodName)
            assertEquals(favourite.nutrients, saved.nutrients)
            assertEquals(GoogleHealthLogService.FAILURE_MESSAGE, saved.fitbitSyncError)
            assertNotNull(saved.fitbitSyncAttemptId)
            assertTrue(globalMessages.isEmpty())
            verify(remote, times(1)).logFood(any())
        } finally { models.clear(); db.close(); context.deleteDatabase(name) }
    }

    private fun persistsBeforeSync(connected: Boolean): Unit = runTest {
        val context = RuntimeEnvironment.getApplication()
        val name = "owned-favourite-sync-${UUID.randomUUID()}"
        fun open() = Room.databaseBuilder(context, AppDatabase::class.java, name).allowMainThreadQueries().build()
        var db = open()
        val gate = BackupStateGate(context)
        fun logger() = RoomMealLoggerImpl(db.loggedMealDao(), db.savedMealDao(), mock(), gate)
        val favourite = SavedMeal(4, "Two eggs", "favourite.jpg",
            listOf(NutrientDetail("Calories", 150.0, "kcal")), 150.0, 12.0, 0.0, 10.0)
        try {
            var meals = logger(); meals.insertSavedMeal(favourite)
            val fitbit = mock<GoogleHealthLogService>()
            whenever(fitbit.isConnected()).thenReturn(connected)
            val invoked = CompletableDeferred<LoggedMeal>()
            doSuspendableAnswer { invocation ->
                invoked.complete(invocation.getArgument(0)); awaitCancellation()
            }.whenever(fitbit).logMealToGoogleHealthIfConnected(any(), eq(false))
            val vm = SavedMealsViewModel(meals, fitbit, gate)
            models.put("favourites", vm)
            val before = System.currentTimeMillis()
            vm.logMeal(favourite)
            val sent = invoked.await()
            val saved = meals.getMealById(sent.id)!!
            assertTrue(saved.id > 0)
            assertEquals(sent, saved)
            assertEquals(favourite.name, saved.foodName)
            assertEquals(favourite.nutrients, saved.nutrients)
            assertEquals(favourite.imageUrl, saved.imageFileName)
            assertTrue(saved.timestamp in before..System.currentTimeMillis())
            if (connected) {
                assertEquals(GoogleHealthLogService.PENDING_MESSAGE, saved.fitbitSyncError)
                assertNotNull(saved.fitbitSyncAttemptId)
            } else { assertNull(saved.fitbitSyncError); assertNull(saved.fitbitSyncAttemptId) }
            models.clear(); db.close(); db = open(); meals = logger()
            assertEquals(saved, meals.getMealById(sent.id))
            assertEquals(listOf(favourite), meals.getAllSavedMeals().first())
            models.put("reopened", SavedMealsViewModel(meals, fitbit, gate))
            assertEquals(1, meals.getAllMeals().first().size)
            verify(fitbit, times(1)).logMealToGoogleHealthIfConnected(any(), eq(false))
        } finally { models.clear(); db.close(); context.deleteDatabase(name) }
    }
}
