package com.mrperfectlyfine.petu

import android.app.Application
import androidx.hilt.work.HiltWorkerFactory
import androidx.work.Configuration
import com.mrperfectlyfine.petu.core.common.IoDispatcher
import com.mrperfectlyfine.petu.core.common.PetuDiagnostics
import com.mrperfectlyfine.petu.core.ui.feedback.ActionFeedback
import dagger.hilt.android.HiltAndroidApp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltAndroidApp
class App : Application(), Configuration.Provider {

    @Inject
    lateinit var workerFactory: HiltWorkerFactory

    @Inject
    lateinit var miniAppInitializer: MiniAppInitializer

    @Inject
    lateinit var actionFeedback: ActionFeedback

    private lateinit var startupDispatcher: CoroutineDispatcher
    private val processScope by lazy { CoroutineScope(SupervisorJob() + startupDispatcher) }

    @Inject
    fun injectStartupDispatcher(@IoDispatcher dispatcher: CoroutineDispatcher) {
        startupDispatcher = dispatcher
    }

    override val workManagerConfiguration: Configuration
        get() = Configuration.Builder()
            .setWorkerFactory(workerFactory)
            .build()

    override fun onCreate() {
        super.onCreate()
        initializeProcessWork()
    }

    internal fun initializeProcessWork() {
        processScope.launch {
            try {
                miniAppInitializer.initialize()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                PetuDiagnostics.failure("app.startup", "initialization_failed", error)
                actionFeedback.show("Couldn't start Petu's background tasks. Restart Petu to try again.")
            }
        }
    }
}
