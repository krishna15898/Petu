package com.mrperfectlyfine.petu.feature.finance.ui.settings

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.mrperfectlyfine.petu.core.backup.BackupStateGate
import com.mrperfectlyfine.petu.core.ui.feedback.ActionFeedback
import com.mrperfectlyfine.petu.feature.finance.domain.ingestion.FinanceConsentState
import com.mrperfectlyfine.petu.feature.finance.domain.ingestion.notification.*
import com.mrperfectlyfine.petu.feature.finance.domain.repository.FinanceRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch

internal data class TrackedAppChoice(val app: NotificationApp, val enabled: Boolean, val listed: Boolean)

@HiltViewModel
class FinanceTrackedAppsViewModel @Inject constructor(
    private val repository: FinanceRepository,
    private val consent: FinanceConsentState,
    private val catalog: NotificationAppCatalog,
    private val gate: BackupStateGate,
    private val feedback: ActionFeedback,
    private val saved: SavedStateHandle,
) : ViewModel() {
    val trackingPatterns = consent.trackingPatterns
    fun removeTrackingPattern(id: String) {
        val generation = try { gate.captureCommandGeneration() } catch (error: IllegalStateException) {
            feedback.show(error.message ?: "Wait for restore to finish."); return
        }
        viewModelScope.launch {
            try { gate.withCommandGeneration(generation) { consent.removeTrackingPattern(id) } }
            catch (cancelled: CancellationException) { throw cancelled }
            catch (_: Exception) { feedback.show("Couldn't remove this tracking format. Please try again.") }
        }
    }

    private val available = MutableStateFlow<List<NotificationApp>>(emptyList())
    val search = saved.getStateFlow("app_search", "")
    val selected = saved.getStateFlow("apps_to_add", arrayListOf<String>())
    internal val choices = combine(available, consent.trackedApps) { apps, overrides ->
        val sms = catalog.defaultSmsPackage()
        apps.map { app ->
            TrackedAppChoice(app, NotificationAppTracking.enabled(app.packageName, app.label, sms, overrides),
                overrides.any { it.packageName == app.packageName } || app.packageName == sms ||
                    NotificationAppTracking.financeDefault(app.packageName, app.label))
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    init { refresh() }
    fun refresh() {
        viewModelScope.launch {
            try {
                available.value = catalog.apps(repository.getAllRawMessagesSnapshot(), consent.trackedApps.first())
            } catch (cancelled: CancellationException) { throw cancelled }
            catch (_: Exception) { feedback.show("Couldn't load apps. Reopen this page to try again.") }
        }
    }
    fun search(value: String) { saved["app_search"] = value }
    fun select(packageName: String) {
        saved["apps_to_add"] = ArrayList(selected.value.toSet().let { if (packageName in it) it - packageName else it + packageName })
    }
    fun setEnabled(app: NotificationApp, enabled: Boolean) {
        val generation = try { gate.captureCommandGeneration() } catch (error: IllegalStateException) {
            feedback.show(error.message ?: "Wait for restore to finish."); return
        }
        viewModelScope.launch {
            try { gate.withCommandGeneration(generation) { consent.setTrackedApp(TrackedNotificationApp(app.packageName, app.label, enabled)) } }
            catch (cancelled: CancellationException) { throw cancelled }
            catch (_: Exception) { feedback.show("Couldn't save tracked apps. Please try again.") }
        }
    }
    fun addSelected(onAdded: () -> Unit) {
        val pending = selected.value.toSet()
        val apps = available.value.filter { it.packageName in pending }
        if (apps.isEmpty()) return
        val generation = try { gate.captureCommandGeneration() } catch (error: IllegalStateException) {
            feedback.show(error.message ?: "Wait for restore to finish."); return
        }
        viewModelScope.launch {
            try {
                gate.withCommandGeneration(generation) {
                    // One durable edit keeps a multi-app choice atomic across backup snapshots.
                    consent.setTrackedApps(apps.map { TrackedNotificationApp(it.packageName, it.label, true) })
                }
                saved["apps_to_add"] = arrayListOf<String>()
                onAdded()
            } catch (cancelled: CancellationException) { throw cancelled }
            catch (_: Exception) { feedback.show("Couldn't add tracked apps. Please try again.") }
        }
    }
}
