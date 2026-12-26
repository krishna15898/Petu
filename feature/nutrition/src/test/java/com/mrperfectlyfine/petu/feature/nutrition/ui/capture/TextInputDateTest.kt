package com.mrperfectlyfine.petu.feature.nutrition.ui.capture

import android.graphics.Bitmap
import android.net.Uri
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModelStore
import com.mrperfectlyfine.petu.core.ai.catalog.ModelInfo
import com.mrperfectlyfine.petu.core.ai.provider.ProviderId
import com.mrperfectlyfine.petu.core.ai.settings.AiSettings
import com.mrperfectlyfine.petu.core.ai.task.LlmRouter
import com.mrperfectlyfine.petu.core.backup.BackupStateGate
import com.mrperfectlyfine.petu.feature.nutrition.data.model.LoggedMeal
import com.mrperfectlyfine.petu.feature.nutrition.domain.async.NutritionLocalAnalysisScheduler
import com.mrperfectlyfine.petu.feature.nutrition.domain.repository.ImagePersistor
import com.mrperfectlyfine.petu.feature.nutrition.domain.repository.MealLogger
import com.mrperfectlyfine.petu.feature.nutrition.ui.navigation.CaptureRoute
import com.mrperfectlyfine.petu.feature.nutrition.ui.navigation.TextInputRoute
import java.io.File
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.selects.select
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.After
import org.junit.Before
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.kotlin.*
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29], manifest = Config.NONE)
@OptIn(ExperimentalCoroutinesApi::class)
class TextInputDateTest {
    private val store = ViewModelStore()
    private val meals = mock<MealLogger>()
    private val scheduler = mock<NutritionLocalAnalysisScheduler>()
    private val images = mock<ImagePersistor>()
    private val selected = LocalDate.of(2026, 10, 8)

    @Before fun prepare() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After fun close() {
        store.clear()
        Dispatchers.resetMain()
    }

    private suspend fun model(state: SavedStateHandle): TextInputViewModel {
        val router = mock<LlmRouter>()
        val settings = mock<AiSettings>()
        val model = ModelInfo("test-vision", ProviderId.GEMINI, "Test model", supportsVision = true)
        whenever(settings.modelIdFor(com.mrperfectlyfine.petu.core.ai.settings.AiMiniApp.NUTRITION)).thenReturn(flowOf(model.id))
        whenever(router.resolve(any())).thenReturn(model)
        whenever(meals.logMeal(any())).thenReturn(91L)
        whenever(scheduler.newJobId()).thenReturn("capture-job")
        whenever(images.saveImage(any())).thenReturn("captured-photo.png")
        return TextInputViewModel(router, settings, meals, images, scheduler,
            RuntimeEnvironment.getApplication(), BackupStateGate(RuntimeEnvironment.getApplication()), state)
            .also { store.put("capture", it) }
    }

    private fun restoredTextState(): SavedStateHandle {
        val capture = Json.decodeFromString<CaptureRoute>(Json.encodeToString(CaptureRoute(selected.toEpochDay())))
        val text = Json.decodeFromString<TextInputRoute>(Json.encodeToString(TextInputRoute(capture.selectedDateEpochDay)))
        val state = SavedStateHandle(mapOf("selectedDateEpochDay" to text.selectedDateEpochDay))
        return SavedStateHandle(state.keys().associateWith { state.get<Any?>(it) })
    }

    @Test fun `restored capture date becomes the pending text meals durable timestamp`() = runBlocking {
        val model = model(restoredTextState())
        val queued = async(start = CoroutineStart.UNDISPATCHED) { model.navigationEvent.first() }
        model.performTextAnalysis("Two eggs")
        assertEquals(TextInputNavigationEvent.Queued(91), queued.await())
        val meal = argumentCaptor<LoggedMeal>()
        verify(meals, times(1)).logMeal(meal.capture())
        assertEquals(selected, Instant.ofEpochMilli(meal.firstValue.timestamp).atZone(ZoneId.systemDefault()).toLocalDate())
        assertEquals("Two eggs", meal.firstValue.analysisInputText)
        assertEquals(NutritionLocalAnalysisScheduler.STATUS_PENDING, meal.firstValue.analysisStatus)
        verify(scheduler, times(1)).enqueue(91, "capture-job")
        Unit
    }

    @Test fun `explicit timestamp still overrides the selected capture day`() = runBlocking {
        val model = model(restoredTextState())
        val explicit = Instant.parse("2026-10-09T15:23:45.789Z").toEpochMilli()
        val queued = async(start = CoroutineStart.UNDISPATCHED) { model.navigationEvent.first() }
        model.performTextAnalysis("Rice bowl", timestamp = explicit)
        queued.await()
        val meal = argumentCaptor<LoggedMeal>()
        verify(meals).logMeal(meal.capture())
        assertEquals(explicit, meal.firstValue.timestamp)
        Unit
    }

    @Test(timeout = 10_000)
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    fun `photo captured today is queued on the restored selected day`() = runBlocking {
        val model = model(restoredTextState())
        val file = File.createTempFile("nutrition-date-", ".png", RuntimeEnvironment.getApplication().cacheDir)
        val bitmap = Bitmap.createBitmap(2, 2, Bitmap.Config.ARGB_8888)
        try {
            file.outputStream().use { assertTrue(bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)) }
            val analysis = model.performCapturedPhotoAnalysis(file)
            // Rotation can leave navigation temporarily uncollected. Staging cleanup
            // must finish without waiting for a screen to receive the queued event.
            file.awaitCleanup()
            val queued = async(start = CoroutineStart.UNDISPATCHED) { model.navigationEvent.first() }
            val failed = async(start = CoroutineStart.UNDISPATCHED) { model.uiState.first { it.error != null } }
            try {
                val event = select {
                    queued.onAwait { it }
                    failed.onAwait { error(it.error.orEmpty()) }
                }
                assertEquals(TextInputNavigationEvent.Queued(91), event)
                analysis.join()
                val meal = argumentCaptor<LoggedMeal>()
                verify(meals, times(1)).logMeal(meal.capture())
                assertEquals(selected, Instant.ofEpochMilli(meal.firstValue.timestamp).atZone(ZoneId.systemDefault()).toLocalDate())
                assertEquals("captured-photo.png", meal.firstValue.imageFileName)
                assertNull(meal.firstValue.originalContext)
                assertEquals(null, meal.firstValue.analysisInputText)
                verify(scheduler, times(1)).enqueue(91, "capture-job")
            } finally {
                queued.cancel()
                failed.cancel()
            }
        } finally {
            bitmap.recycle()
            file.delete()
        }
        Unit
    }

    @Test fun unexpectedQueueFailureShowsAnActionableMessage() = runBlocking {
        val model = model(SavedStateHandle())
        whenever(meals.logMeal(any())).thenThrow(IllegalStateException("synthetic diagnostic detail"))

        model.performTextAnalysis("Apple juice")

        assertEquals("Couldn't start meal analysis. Please try again.", model.uiState.value.error)
        assertFalse(model.uiState.value.isLoading)
        verify(scheduler, never()).enqueue(any(), any())
    }

    @Test(timeout = 10_000)
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    fun `failed capture deletes its own file and failed gallery decoding preserves the original`() = runBlocking {
        val model = model(restoredTextState())
        val cache = RuntimeEnvironment.getApplication().cacheDir
        val captured = File.createTempFile("nutrition-capture-", ".jpg", cache).apply { writeText("invalid fixture") }
        val selected = File.createTempFile("nutrition-gallery-", ".jpg", cache).apply { writeText("invalid fixture") }
        try {
            val galleryFailure = async(start = CoroutineStart.UNDISPATCHED) { model.uiState.first { it.error != null } }
            model.performImageAnalysis(Uri.fromFile(selected))
            galleryFailure.await()
            assertTrue(selected.exists())

            model.performCapturedPhotoAnalysis(captured).join()
            assertNotNull(model.uiState.value.error)
            captured.awaitCleanup()
            assertTrue(selected.exists())
        } finally {
            captured.delete()
            selected.delete()
        }
    }

    @Test(timeout = 15_000)
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    fun failedInsertCleansOnlyAnUnclaimedPrivateCopy() = runBlocking {
        val model = model(restoredTextState())
        val cache = RuntimeEnvironment.getApplication().cacheDir
        val bitmap = Bitmap.createBitmap(2, 2, Bitmap.Config.ARGB_8888)
        try {
            whenever(meals.logMeal(any())).thenThrow(IllegalStateException("synthetic insert error"))
            for (committed in listOf(false, true)) {
                val input = File.createTempFile("capture-", ".png", cache)
                input.outputStream().use { assertTrue(bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)) }
                val saved = File.createTempFile("saved-", ".jpg", cache)
                whenever(images.getImageFile("captured-photo.png")).thenReturn(saved)
                whenever(meals.hasLoggedPhoto("captured-photo.png")).thenReturn(committed)
                model.performCapturedPhotoAnalysis(input).join()
                assertFalse(input.exists())
                assertEquals(committed, saved.exists())
                saved.delete()
            }
        } finally {
            bitmap.recycle()
        }
    }

    @Test fun captureReturningAfterViewModelClearedDisposesOnlyItsOwnFile() = runBlocking {
        val model = model(restoredTextState())
        val cache = RuntimeEnvironment.getApplication().cacheDir
        val pending = File.createTempFile("petu_capture_", ".jpg", cache)
        val other = File.createTempFile("petu_capture_", ".jpg", cache)
        try {
            store.clear()
            model.performCapturedPhotoAnalysis(pending).join()
            assertFalse(pending.exists())
            assertTrue(other.exists())
            verifyNoInteractions(meals, images, scheduler)
        } finally {
            pending.delete()
            other.delete()
        }
        Unit
    }

    private suspend fun File.awaitCleanup() = withTimeout(5_000) {
        while (exists()) delay(10)
    }

    @Test fun photoAvailabilityUsesNutritionChoiceInsteadOfTheSharedDefault() = runBlocking {
        val settings = mock<AiSettings>()
        whenever(settings.defaultModelId).thenReturn(flowOf("local-qwen2.5-1.5b"))
        whenever(settings.modelIdFor(com.mrperfectlyfine.petu.core.ai.settings.AiMiniApp.NUTRITION)).thenReturn(flowOf("gpt-6-sol"))
        val model = TextInputViewModel(mock(), settings, meals, images, scheduler,
            RuntimeEnvironment.getApplication(), BackupStateGate(RuntimeEnvironment.getApplication()), restoredTextState())
        store.put("photo-capability", model)
        assertTrue(model.photoAnalysisSupported.first())
        verify(settings, org.mockito.kotlin.never()).defaultModelId
        Unit
    }

}
