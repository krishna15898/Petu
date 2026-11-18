package com.mrperfectlyfine.petu.core.ai.provider.local

import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29], manifest = Config.NONE)
class RetiredLocalModelsTest {
    @Test fun oldFilesCannotEnableRetiredModelsOrStartDownloads() {
        val context = RuntimeEnvironment.getApplication()
        val manager = ModelManager(context)
        for (id in listOf("local-qwen3-0.6b", "local-qwen3.5-0.8b", "local-phi4-mini")) {
            val file = ModelManager.fileFor(context, id)
            file.parentFile!!.mkdirs(); file.writeText("synthetic retired file")
            try {
                assertFalse(manager.isDownloaded(id))
                assertNull(manager.localModelFile(id))
                // WorkManager is deliberately uninitialized: rejection must happen before enqueue.
                manager.requestDownload(id)
                assertTrue(file.exists())
            } finally { file.delete() }
        }
    }
}
