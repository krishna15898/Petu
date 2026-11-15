package com.mrperfectlyfine.petu.core.ai.provider.local

import com.mrperfectlyfine.petu.core.ai.catalog.ModelCatalog
import com.mrperfectlyfine.petu.core.ai.provider.LlmPart
import com.mrperfectlyfine.petu.core.ai.provider.LlmRequest
import com.mrperfectlyfine.petu.core.common.AppError
import com.mrperfectlyfine.petu.core.common.AppResult
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.Implementation
import org.robolectric.annotation.Implements
import org.robolectric.shadows.ShadowProcess

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29], manifest = Config.NONE, shadows = [BitnessProcess::class])
class LocalRuntimeCompatibilityTest {
    @Test fun processBitnessBlocksDownloadAndInferenceWithoutDeletingExistingModels() = runBlocking {
        val context = RuntimeEnvironment.getApplication()
        val id = "local-gemma4-e2b"
        val file = ModelManager.fileFor(context, id)
        file.parentFile!!.mkdirs()
        file.writeText("synthetic retained model")
        try {
            BitnessProcess.is64BitProcess = false
            val manager = ModelManager(context)
            assertFalse(manager.isRuntimeCompatible)
            assertTrue(manager.isDownloaded(id))
            // WorkManager is uninitialized: even programmatic requests must stop before enqueue.
            manager.requestDownload(id)
            val result = LocalLlmProvider(context, manager).generate(LlmRequest(
                model = ModelCatalog.find(id)!!, system = null, parts = listOf(LlmPart.Text("synthetic meal")),
            ))
            assertEquals(AppResult.Failure(AppError.Llm.IncompatibleLocalRuntime), result)
            assertTrue(file.exists())
            BitnessProcess.is64BitProcess = true
            assertTrue(manager.isRuntimeCompatible)
            assertEquals(file, manager.localModelFile(id))
            manager.delete(id)
            assertFalse(file.exists())
        } finally {
            file.delete()
            BitnessProcess.is64BitProcess = false
        }
    }
}

@Implements(android.os.Process::class)
class BitnessProcess : ShadowProcess() {
    companion object {
        var is64BitProcess = false
        @JvmStatic @Implementation fun is64Bit(): Boolean = is64BitProcess
    }
}
