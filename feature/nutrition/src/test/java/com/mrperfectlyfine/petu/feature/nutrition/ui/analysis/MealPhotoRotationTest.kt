package com.mrperfectlyfine.petu.feature.nutrition.ui.analysis

import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.ImageDecoder
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModelStore
import androidx.room.Room
import com.mrperfectlyfine.petu.core.backup.AutoBackupScheduler
import com.mrperfectlyfine.petu.core.backup.BackupStateGate
import com.mrperfectlyfine.petu.core.miniapp.BackupReadContext
import com.mrperfectlyfine.petu.core.miniapp.BackupWriteContext
import com.mrperfectlyfine.petu.feature.nutrition.data.db.AppDatabase
import com.mrperfectlyfine.petu.feature.nutrition.data.model.LoggedMeal
import com.mrperfectlyfine.petu.feature.nutrition.data.repository.InternalStorageImagePersistorImpl
import com.mrperfectlyfine.petu.feature.nutrition.data.repository.RoomMealLoggerImpl
import com.mrperfectlyfine.petu.feature.nutrition.domain.model.NutrientDetail
import com.mrperfectlyfine.petu.feature.nutrition.domain.repository.NutritionTargetRepository
import com.mrperfectlyfine.petu.feature.nutrition.domain.repository.UserPreferences
import com.mrperfectlyfine.petu.feature.nutrition.domain.repository.UserPreferencesRepository
import com.mrperfectlyfine.petu.feature.nutrition.domain.service.NutritionBackupContributor
import java.io.File
import java.util.concurrent.Executor
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.*
import org.junit.*
import org.junit.Assert.*
import org.junit.runner.RunWith
import org.mockito.kotlin.*
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29], manifest = Config.NONE)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class MealPhotoRotationTest {
    private val context = RuntimeEnvironment.getApplication()
    private val gate = BackupStateGate(context)
    private val backup = mock<AutoBackupScheduler>()
    private val db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
        .allowMainThreadQueries().setQueryExecutor(Executor { it.run() }).setTransactionExecutor(Executor { it.run() }).build()
    private val meals = RoomMealLoggerImpl(db.loggedMealDao(), db.savedMealDao(), backup, gate)
    private val images = InternalStorageImagePersistorImpl(context, gate)
    private val store = ViewModelStore()
    @Before fun prepare() { Dispatchers.setMain(UnconfinedTestDispatcher()) }
    @After fun close() { store.clear(); db.close(); Dispatchers.resetMain() }

    private suspend fun meal(): LoggedMeal {
        val bitmap = Bitmap.createBitmap(40, 80, Bitmap.Config.ARGB_8888)
        bitmap.eraseColor(Color.RED)
        val name = images.saveImage(bitmap)!!
        bitmap.recycle()
        val row = LoggedMeal(foodName = "Synthetic sideways meal", imageFileName = name,
            timestamp = 1234, nutrients = listOf(NutrientDetail("Calories", 140.0, "kcal")), googleHealthLogName = "users/test-user/dataTypes/nutrition-log/dataPoints/77")
        return row.copy(id = meals.logMeal(row))
    }
    @Test fun rotateSavesOnlyANewPhotoAndSurvivesReopeningAndPortableBackup() = runBlocking {
        val row = meal(); val originalFile = images.getImageFile(row.imageFileName!!)!!
        val originalBytes = originalFile.readBytes()
        val fitbit = mock<com.mrperfectlyfine.petu.feature.nutrition.domain.service.GoogleHealthLogService>()
        val vm = AnalysisViewModel(mock(), meals, images, fitbit, gate, SavedStateHandle(), mock(), mock(), mock())
        store.put("photo", vm); vm.loadLoggedMealById(row.id)
        withTimeout(5_000) { vm.uiState.first { !it.isLoading && it.mealId == row.id } }
        vm.rotatePhoto()
        withTimeout(5_000) { vm.uiState.first { !it.isRotatingPhoto } }
        val saved = meals.getMealById(row.id)!!
        assertNotEquals(row.imageFileName, saved.imageFileName)
        assertEquals(row.copy(imageFileName = saved.imageFileName), saved)
        assertArrayEquals(originalBytes, originalFile.readBytes())
        val rotated = ImageDecoder.decodeBitmap(ImageDecoder.createSource(images.getImageFile(saved.imageFileName!!)!!))
        assertEquals(80, rotated.width); assertEquals(40, rotated.height); rotated.recycle()
        assertEquals(saved.imageFileName, vm.uiState.value.imageFileName)
        verifyNoInteractions(fitbit)
        verify(backup, times(2)).requestBackup() // insert and photo-only update

        val archived = mutableMapOf<String, File>()
        val targets = mock<NutritionTargetRepository>()
        whenever(targets.getAllTargets()).thenReturn(flowOf(emptyList()))
        val preferences = mock<UserPreferencesRepository>()
        whenever(preferences.userPreferences).thenReturn(flowOf(UserPreferences()))
        val contributor = NutritionBackupContributor(meals, targets, preferences, mock(), mock(), mock(), context)
        val payload = contributor.export(object : BackupWriteContext {
            override suspend fun putFile(relativePath: String, source: File) {
                archived[relativePath] = File(context.cacheDir, "archived-photo.jpg").also { source.copyTo(it, overwrite = true) }
            }
        })
        assertEquals(1, archived.size)
        contributor.import(payload, contributor.version, object : BackupReadContext {
            override suspend fun getFile(relativePath: String) = archived[relativePath]
        })
        assertEquals(saved, meals.getMealById(row.id))
        vm.loadLoggedMealById(row.id)
        withTimeout(5_000) { vm.uiState.first { !it.isLoading } }
        assertEquals(saved.imageFileName, vm.uiState.value.imageFileName)
    }
    @Test fun stalePhotoReplacementCannotOverwriteANewerPhotoOrResurrectADeletedMeal() = runBlocking {
        val row = meal()
        assertTrue(meals.replaceMealPhoto(row.id, row.imageFileName!!, "newer.jpg"))
        assertFalse(meals.replaceMealPhoto(row.id, row.imageFileName, "stale.jpg"))
        assertEquals("newer.jpg", meals.getMealById(row.id)!!.imageFileName)
        meals.deleteMealById(row.id)
        assertFalse(meals.replaceMealPhoto(row.id, "newer.jpg", "deleted.jpg"))
        assertNull(meals.getMealById(row.id))
        assertEquals(0, db.loggedMealDao().fitbitDeletionAttempts("users/test-user/dataTypes/nutrition-log/dataPoints/77"))
    }
}
