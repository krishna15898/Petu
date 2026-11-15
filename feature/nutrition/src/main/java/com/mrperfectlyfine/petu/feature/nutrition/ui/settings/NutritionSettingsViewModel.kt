package com.mrperfectlyfine.petu.feature.nutrition.ui.settings

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.mrperfectlyfine.petu.core.integrations.googlehealth.GoogleHealthConnectLauncher
import com.mrperfectlyfine.petu.core.integrations.googlehealth.GoogleHealthAuthRepository
import com.mrperfectlyfine.petu.core.ui.feedback.ActionFeedback
import com.mrperfectlyfine.petu.core.backup.BackupStateGate
import com.mrperfectlyfine.petu.feature.nutrition.data.db.LoggedMealDao
import com.mrperfectlyfine.petu.feature.nutrition.domain.service.GoogleHealthLogService
import com.mrperfectlyfine.petu.feature.nutrition.ui.launchNutritionAction
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

@HiltViewModel
class NutritionSettingsViewModel @Inject constructor(
    private val launcher: GoogleHealthConnectLauncher,
    private val repository: GoogleHealthAuthRepository,
    private val feedback: ActionFeedback,
    private val dao: LoggedMealDao,
    private val sync: GoogleHealthLogService,
    private val gate: BackupStateGate,
) : ViewModel() {
    val linked = repository.observeLinked().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), false)
    val unconfirmedUploads = combine(dao.orphanGoogleHealthUploads(), sync.activeAttempts) { uploads, active ->
        uploads.filter { it.attemptId !in active }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    fun clearReviewedUpload(attempt: String) {
        viewModelScope.launchNutritionAction(gate, onRecoveryRequired = feedback::show) {
            if (attempt !in sync.activeAttempts.value && dao.orphanGoogleHealthUploads().first().any { it.attemptId == attempt })
                dao.completeGoogleHealthUpload(attempt)
        }
    }
    fun connectGoogleHealth(context: Context) = launcher.launch(context)
    fun permissionsUnavailable() = feedback.show("No browser is available to open Google account permissions.")
    fun disconnectGoogleHealth() {
        viewModelScope.launch {
            try { repository.disconnect(); feedback.show("Google Health disconnected. Your meals remain saved.") }
            catch (cancelled: CancellationException) { throw cancelled }
            catch (_: Exception) { feedback.show("Couldn't disconnect Google Health. Try again.") }
        }
    }
}
