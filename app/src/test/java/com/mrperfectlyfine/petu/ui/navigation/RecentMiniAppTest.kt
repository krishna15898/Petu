package com.mrperfectlyfine.petu.ui.navigation

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.lifecycle.ViewModelStore
import com.mrperfectlyfine.petu.core.datastore.DataStoreFactory
import com.mrperfectlyfine.petu.core.miniapp.MiniApp
import com.mrperfectlyfine.petu.core.miniapp.MiniAppManifest
import com.mrperfectlyfine.petu.core.miniapp.MiniAppRegistry
import java.io.File
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.*
import org.junit.Assert.*
import org.junit.rules.TemporaryFolder
import org.mockito.kotlin.*

@OptIn(ExperimentalCoroutinesApi::class)
class RecentMiniAppTest {
    @get:Rule val files = TemporaryFolder()
    @Before fun prepare() { Dispatchers.setMain(UnconfinedTestDispatcher()) }
    @After fun close() { Dispatchers.resetMain() }

    @Test fun lastVisibleAppSurvivesReopeningAndUnknownAppsCannotReplaceIt() = runBlocking {
        val app = mock<MiniApp>()
        whenever(app.manifest).thenReturn(MiniAppManifest("nutrition", "Nutrition", mock(), entryRoute = HomeRoute, order = 0))
        val registry = MiniAppRegistry(setOf(app))
        val file = File(files.root, "navigation.preferences_pb")
        suspend fun useStore(action: suspend (MiniAppRegistryHolder) -> Unit) {
            val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
            val models = ViewModelStore()
            try {
                val data = PreferenceDataStoreFactory.create(scope = scope, produceFile = { file })
                val factory = mock<DataStoreFactory>()
                whenever(factory.forFeature("shell_navigation")).thenReturn(data)
                val holder = MiniAppRegistryHolder(registry, factory)
                models.put("holder", holder)
                action(holder)
            } finally { models.clear(); scope.coroutineContext[Job]!!.cancelAndJoin() }
        }
        useStore { holder ->
            holder.rememberMiniApp("nutrition")
            assertEquals("nutrition", withTimeout(10_000) { holder.recentMiniAppId.first { it != null } })
        }
        useStore { holder ->
            assertEquals("nutrition", withTimeout(10_000) { holder.recentMiniAppId.first { it != null } })
            holder.rememberMiniApp("retired-or-unknown")
            assertEquals("nutrition", holder.recentMiniAppId.value)
        }
    }
}
