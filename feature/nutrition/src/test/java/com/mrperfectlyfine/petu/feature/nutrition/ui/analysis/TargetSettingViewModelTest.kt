package com.mrperfectlyfine.petu.feature.nutrition.ui.analysis

import androidx.lifecycle.ViewModelStore
import androidx.room.Room
import androidx.work.*
import androidx.work.ListenableWorker.Result
import androidx.work.impl.utils.futures.SettableFuture
import com.mrperfectlyfine.petu.core.ai.task.*
import com.mrperfectlyfine.petu.core.backup.BackupStateGate
import com.mrperfectlyfine.petu.core.common.*
import com.mrperfectlyfine.petu.core.miniapp.BackupWriteContext
import com.mrperfectlyfine.petu.feature.nutrition.data.db.AppDatabase
import com.mrperfectlyfine.petu.feature.nutrition.data.model.*
import com.mrperfectlyfine.petu.feature.nutrition.data.repository.RoomNutritionTargetRepositoryImpl
import com.mrperfectlyfine.petu.feature.nutrition.domain.ai.*
import com.mrperfectlyfine.petu.feature.nutrition.domain.async.*
import com.mrperfectlyfine.petu.feature.nutrition.domain.model.NutrientDetail
import com.mrperfectlyfine.petu.feature.nutrition.domain.repository.*
import com.mrperfectlyfine.petu.feature.nutrition.domain.service.NutritionBackupContributor
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.test.*
import kotlinx.serialization.json.*
import org.junit.*
import org.junit.Assert.*
import org.junit.runner.RunWith
import org.mockito.kotlin.*
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.io.File
import java.util.UUID

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29], manifest = Config.NONE)
class TargetSettingViewModelTest {
    private val store = ViewModelStore()
    private val context get() = RuntimeEnvironment.getApplication()
    private val gate by lazy { BackupStateGate(context) }
    private val db by lazy { Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).allowMainThreadQueries().build() }
    private val targets by lazy { RoomNutritionTargetRepositoryImpl(db.nutritionTargetDao(), mock(), gate) }
    private val jobs by lazy { NutritionTargetJobs(db, gate, mock()) }
    private val scheduler = mock<NutritionTargetScheduler>()
    private val policy = mock<LocalAiExecutionPolicy>()
    private val llm = mock<LlmService>()
    private val preferences = mock<UserPreferencesRepository> { on { userPreferences } doReturn flowOf(UserPreferences()) }
    private val modelId = "local-gemma4-e2b"

    @Before fun prepare() { Dispatchers.setMain(UnconfinedTestDispatcher()) }
    @After fun close() { store.clear(); db.close(); Dispatchers.resetMain() }
    private suspend fun model() = TargetSettingViewModel(jobs, scheduler, policy, preferences, gate).also {
        whenever(policy.readyModelId(NutritionTasks.computeTargets)).thenReturn(modelId)
        store.put("profile", it)
    }
    private fun valid(vm: TargetSettingViewModel) { vm.onWeightChange("70.5"); vm.onHeightChange("170.5"); vm.onAgeChange("30") }
    private suspend fun queue(vm: TargetSettingViewModel): NutritionTargetJob {
        vm.calculateTargets()
        val event = withTimeout(5000) { vm.navigationEvent.first() }
        assertNull(event.targetsJson)
        assertEquals("Calculating targets in the background", event.message)
        return checkNotNull(jobs.snapshot())
    }
    private fun worker(jobId: String): NutritionTargetWorker {
        val params = mock<WorkerParameters>()
        whenever(params.id).thenReturn(UUID.randomUUID())
        whenever(params.inputData).thenReturn(workDataOf(NutritionTargetScheduler.KEY_JOB_ID to jobId))
        val foreground = mock<ForegroundUpdater>()
        whenever(foreground.setForegroundAsync(any(), any(), any())).thenReturn(SettableFuture.create<Void>().also { it.set(null) })
        whenever(params.foregroundUpdater).thenReturn(foreground)
        return NutritionTargetWorker(context, params, llm, jobs, gate)
    }
    private suspend fun response(value: AppResult<NutritionTargetsResponse>) {
        whenever(llm.executeWithModelId(eq(modelId), eq(NutritionTasks.computeTargets), isNull(), any())).thenReturn(value)
    }
    private suspend fun rows() = targets.getAllTargets().first().associate { it.name to it.targetAmount }

    @Test fun incompleteOrInvalidProfileNeverCallsAiOrChangesTargets() = runBlocking {
        val vm = model(); vm.calculateTargets(); assertNotNull(vm.uiState.value.error)
        vm.onWeightChange("70.5"); vm.onHeightChange("170")
        for (age in listOf("", "0", "-1", "30.5", "abc")) {
            vm.onAgeChange(age); vm.calculateTargets(); assertEquals(age, vm.uiState.value.age); assertNotNull(vm.uiState.value.error)
        }
        vm.onAgeChange("30")
        for (weight in listOf("0", "-1", "NaN", "Infinity", "abc")) {
            vm.onWeightChange(weight); vm.calculateTargets(); assertNotNull(vm.uiState.value.error)
        }
        assertNull(jobs.snapshot()); assertTrue(rows().isEmpty()); verifyNoInteractions(llm, scheduler)
    }

    @Test fun failedValidRequestRetainsProfileAndRequiresAnotherExplicitAttempt() = runBlocking {
        val failure = AppError.Llm.LocalExecutionFailure("Gemma 4 E2B", LocalExecutionStage.REQUEST, LocalRuntimeStatus.INTERNAL)
        response(AppResult.Failure(failure))
        val vm = model(); valid(vm); val job = queue(vm)
        verifyNoInteractions(llm)
        assertEquals(Result.success(), worker(job.jobId).doWork())
        assertEquals("70.5", vm.uiState.value.weight); assertEquals("170.5", vm.uiState.value.height); assertEquals("30", vm.uiState.value.age)
        assertEquals(failure.toUserMessage(), jobs.snapshot()!!.error)
        assertEquals("FAILED", jobs.snapshot()!!.status); assertFalse(vm.uiState.value.isLoading)
        assertEquals(Result.success(), worker(job.jobId).doWork())
        verify(llm, times(1)).executeWithModelId(eq(modelId), eq(NutritionTasks.computeTargets), isNull(), any())
        val retry = queue(vm); assertNotEquals(job.jobId, retry.jobId)
        worker(retry.jobId).doWork()
        verify(llm, times(2)).executeWithModelId(eq(modelId), eq(NutritionTasks.computeTargets), isNull(), any())
        assertTrue(rows().isEmpty())
    }

    @Test fun malformedAiResultsNeverReplaceExistingTargets() = runBlocking {
        targets.saveTargets(listOf(NutritionTarget("Calories", 2400.0)))
        val vm = model(); valid(vm); val calories = NutrientDetail("Calories", 2200.0, "kcal")
        for (value in listOf(emptyList(), listOf(calories, calories), listOf(calories.copy(name="Unknown nutrient")),
            listOf(calories.copy(amount=-1.0)), listOf(calories.copy(amount=Double.NaN)), listOf(calories.copy(amount=Double.POSITIVE_INFINITY)))) {
            response(AppResult.Success(NutritionTargetsResponse(value)))
            worker(queue(vm).jobId).doWork()
            assertTrue(jobs.snapshot()!!.error!!.contains("Your current targets were kept"))
            assertEquals(mapOf("Calories" to 2400.0), rows())
        }
    }

    @Test fun partialResultMergesCurrentOverridesAndExportsThem() = runBlocking {
        targets.saveTargets(listOf(NutritionTarget("Calories", 2400.0), NutritionTarget("Protein", 75.0)))
        val vm = model(); valid(vm)
        targets.saveTargets(listOf(NutritionTarget("Fat", 90.0)))
        response(AppResult.Success(NutritionTargetsResponse(listOf(NutrientDetail("Calories",2100.0,"kcal"), NutrientDetail("Sugar",0.0,"g")))))
        val job = queue(vm); store.clear() // Leaving/closing the profile screen does not own the calculation.
        worker(job.jobId).doWork()
        val expected = mapOf("Calories" to 2100.0, "Protein" to 75.0, "Fat" to 90.0, "Sugar" to 0.0)
        assertEquals(expected, rows()); assertEquals("SUCCEEDED", jobs.snapshot()!!.status)
        val meals = mock<MealLogger>(); whenever(meals.getAllMeals()).thenReturn(flowOf(emptyList())); whenever(meals.getAllSavedMeals()).thenReturn(flowOf(emptyList()))
        val contributor = NutritionBackupContributor(meals, targets, preferences, mock(), jobs, mock(), context)
        val payload = contributor.export(object: BackupWriteContext { override suspend fun putFile(relativePath:String,source:File)=Unit })
        assertEquals(expected, payload.jsonObject.getValue("targets").jsonArray.associate {
            it.jsonObject.getValue("name").jsonPrimitive.content to it.jsonObject.getValue("targetAmount").jsonPrimitive.double })
    }

    @Test fun aLateResultCannotOverwriteTargetsEditedAfterQueuing() = runBlocking {
        targets.saveTargets(listOf(NutritionTarget("Calories",2400.0)))
        val vm=model();valid(vm);val job=queue(vm)
        targets.saveTargets(listOf(NutritionTarget("Calories",2500.0)))
        response(AppResult.Success(NutritionTargetsResponse(listOf(NutrientDetail("Calories",2100.0,"kcal")))))
        worker(job.jobId).doWork()
        assertEquals(mapOf("Calories" to 2500.0),rows()); assertEquals("FAILED",jobs.snapshot()!!.status)
        assertTrue(jobs.snapshot()!!.error!!.contains("Targets changed"))
    }
    @Test fun restoredPendingWorkUsesFreshIdentityAndRejectsStaleWorker() = runBlocking {
        targets.saveTargets(listOf(NutritionTarget("Calories", 2400.0)))
        val vm = model(); valid(vm); val original = queue(vm)
        val generation = gate.captureCommandGeneration()
        jobs.claim(original.jobId, generation)
        val archived = checkNotNull(jobs.snapshot())
        val reopened = NutritionTargetJobs(db, gate, mock())
        assertEquals("RUNNING", reopened.snapshot()!!.status)
        val meals = mock<MealLogger>()
        whenever(meals.getAllMeals()).thenReturn(flowOf(emptyList()))
        whenever(meals.getAllSavedMeals()).thenReturn(flowOf(emptyList()))
        val targetScheduler = mock<NutritionTargetScheduler>()
        val contributor = NutritionBackupContributor(meals, targets, preferences, mock(), reopened, targetScheduler, context)
        val payload = contributor.export(object : BackupWriteContext {
            override suspend fun putFile(relativePath: String, source: File) = Unit
        })
        assertEquals(archived.jobId, payload.jsonObject.getValue("targetCalculation").jsonObject.getValue("jobId").jsonPrimitive.content)
        contributor.import(payload, contributor.version, object : com.mrperfectlyfine.petu.core.miniapp.BackupReadContext {
            override suspend fun getFile(relativePath: String): File? = null
        })
        verify(targetScheduler).resumeRestoredPending()
        val restored = checkNotNull(reopened.snapshot())
        assertEquals("PENDING", restored.status)
        assertNotEquals(original.jobId, restored.jobId)
        assertEquals(modelId, restored.modelId)
        worker(original.jobId).doWork()
        verifyNoInteractions(llm)
        response(AppResult.Success(NutritionTargetsResponse(listOf(NutrientDetail("Calories", 2100.0, "kcal")))))
        store.clear()
        worker(restored.jobId).doWork()
        assertEquals(mapOf("Calories" to 2100.0), rows())
        assertEquals("SUCCEEDED", reopened.snapshot()!!.status)
    }

    @Test fun invalidArchivedWorkNeverClearsExistingJob() = runBlocking {
        val vm = model(); valid(vm); val original = queue(vm)
        for (invalid in listOf(original.copy(status = "INVALID"), original.copy(profileJson = "{}"),
            original.copy(modelId = ""), original.copy(baselineTargetsJson = "broken"))) {
            try { jobs.restore(invalid); fail("Invalid archive was accepted") } catch (_: IllegalArgumentException) { }
            assertEquals(original, jobs.snapshot())
        }
    }

    @Test fun cancelledWorkerLeavesDurableWorkForOsRecoveryWithoutChangingTargets() = runBlocking {
        targets.saveTargets(listOf(NutritionTarget("Calories", 2400.0)))
        val vm = model(); valid(vm); val job = queue(vm)
        whenever(llm.executeWithModelId(eq(modelId), eq(NutritionTasks.computeTargets), isNull(), any()))
            .thenThrow(CancellationException("OS stopped work"))
        try { worker(job.jobId).doWork(); fail("Cancellation was swallowed") } catch (_: CancellationException) { }
        assertEquals("RUNNING", jobs.snapshot()!!.status)
        assertEquals(mapOf("Calories" to 2400.0), rows())
        response(AppResult.Success(NutritionTargetsResponse(listOf(NutrientDetail("Calories", 2100.0, "kcal")))))
        worker(job.jobId).doWork()
        assertEquals("SUCCEEDED", jobs.snapshot()!!.status)
    }

    @Test fun explicitTargetRetryPinsCurrentLocalSelectionInsteadOfPreviousOnlineProvider() = runBlocking {
        val old = jobs.queue(TargetCalculationProfile("70", "170", "30", "Male", "Sedentary", "Maintain weight"), "gemini-2.5-flash")
        jobs.fail(old.jobId, "Previous provider failed", gate.captureCommandGeneration())
        whenever(policy.readyModelId(NutritionTasks.computeTargets)).thenReturn(modelId)
        val vm = com.mrperfectlyfine.petu.feature.nutrition.ui.settings.NutritionTargetsViewModel(targets, jobs, scheduler, policy, gate)
        store.put("target-retry", vm)
        val requested = CompletableDeferred<String>()
        doSuspendableAnswer { invocation -> requested.complete(invocation.getArgument(0)); Unit }
            .whenever(scheduler).enqueue(any())
        vm.retryCalculation()
        val requestedId = withTimeout(10_000) { requested.await() }
        val fresh = checkNotNull(jobs.snapshot())
        assertEquals(fresh.jobId, requestedId)
        assertNotEquals(old.jobId, fresh.jobId)
        assertEquals(modelId, fresh.modelId)
        assertEquals("PENDING", fresh.status)
        verify(scheduler).enqueue(fresh.jobId)
        response(AppResult.Success(NutritionTargetsResponse(listOf(NutrientDetail("Calories", 2100.0, "kcal")))))
        worker(fresh.jobId).doWork()
        verify(llm).executeWithModelId(eq(modelId), eq(NutritionTasks.computeTargets), isNull(), any())
        verify(llm, never()).executeWithModelId(eq("gemini-2.5-flash"), eq(NutritionTasks.computeTargets), isNull(), any())
        assertEquals(mapOf("Calories" to 2100.0), rows())
    }

    @Test fun undownloadedCurrentSelectionNeverRetriesThePreviousOnlineModel() = runBlocking {
        val old = jobs.queue(TargetCalculationProfile("70", "170", "30", "Male", "Sedentary", "Maintain weight"), "gemini-2.5-flash")
        jobs.fail(old.jobId, "Previous provider failed", gate.captureCommandGeneration())
        val failed = jobs.snapshot()
        whenever(policy.readyModelId(NutritionTasks.computeTargets)).thenReturn(null)
        val vm = com.mrperfectlyfine.petu.feature.nutrition.ui.settings.NutritionTargetsViewModel(targets, jobs, scheduler, policy, gate)
        store.put("target-retry", vm)
        vm.retryCalculation()
        assertEquals(failed, jobs.snapshot())
        assertTrue(vm.error.value.orEmpty().contains("Download"))
        verifyNoInteractions(scheduler, llm)
    }

    @android.annotation.SuppressLint("RestrictedApi")
    @Test fun realPendingTargetBackupRestoresAndSchedulesOnlyAfterRestoreBecomesStable() = runBlocking {
        targets.saveTargets(listOf(NutritionTarget("Calories", 2400.0)))
        val vm = model(); valid(vm); val original = queue(vm)
        val schedulingJobs = spy(jobs)
        whenever(schedulingJobs.state).thenReturn(jobs.state.take(1))
        val targetScheduler = NutritionTargetScheduler(context, schedulingJobs, gate, Dispatchers.Unconfined)
        val manager = mock<androidx.work.impl.WorkManagerImpl>()
        val enqueued = CompletableDeferred<String>()
        val operation = mock<Operation>()
        whenever(operation.result).thenReturn(SettableFuture.create<Operation.State.SUCCESS>().also { it.set(Operation.SUCCESS) })
        whenever(manager.enqueueUniqueWork(any(), any(), any<OneTimeWorkRequest>())).thenAnswer { invocation ->
            assertTrue("No target work may be scheduled inside restore", gate.state.value.isStable)
            enqueued.complete(invocation.getArgument<OneTimeWorkRequest>(2).workSpec.input.getString(NutritionTargetScheduler.KEY_JOB_ID)!!)
            operation
        }
        androidx.work.impl.WorkManagerImpl.setDelegate(manager)
        val release = CompletableDeferred<Unit>()
        try {
            val meals = mock<MealLogger>()
            whenever(meals.getAllMeals()).thenReturn(flowOf(emptyList()))
            whenever(meals.getAllSavedMeals()).thenReturn(flowOf(emptyList()))
            val contributor = NutritionBackupContributor(meals, targets, preferences, mock(), jobs, targetScheduler, context)
            val entered = CompletableDeferred<Unit>()
            val wrapped = object : com.mrperfectlyfine.petu.core.miniapp.BackupContributor by contributor {
                override suspend fun import(payload: JsonElement, payloadVersion: Int, ctx: com.mrperfectlyfine.petu.core.miniapp.BackupReadContext) {
                    contributor.import(payload, payloadVersion, ctx)
                    entered.complete(Unit)
                    release.await()
                }
            }
            val engine = com.mrperfectlyfine.petu.core.backup.BackupEngine(context, gate)
            val archive = java.io.ByteArrayOutputStream().also {
                assertTrue(engine.export(it, listOf(wrapped), 1) is AppResult.Success)
            }.toByteArray()
            val restoring = async(start = CoroutineStart.UNDISPATCHED) {
                engine.import(java.io.ByteArrayInputStream(archive), listOf(wrapped))
            }
            withTimeout(10_000) {
                kotlinx.coroutines.selects.select<Unit> {
                    entered.onAwait { }
                    restoring.onAwait { result -> fail("Restore failed before pending work could be retained: $result") }
                }
            }
            assertTrue(gate.state.value.restoring)
            verifyNoInteractions(manager)
            release.complete(Unit)
            assertTrue(restoring.await() is AppResult.Success)
            val queuedId = withTimeout(10_000) { enqueued.await() }
            val restored = checkNotNull(jobs.snapshot())
            assertNotEquals(original.jobId, restored.jobId)
            assertEquals(restored.jobId, queuedId)
            assertEquals("PENDING", restored.status)
            assertEquals(modelId, restored.modelId)
            assertEquals(mapOf("Calories" to 2400.0), rows())
        } finally {
            release.complete(Unit)
            androidx.work.impl.WorkManagerImpl.setDelegate(null)
        }
    }

}
