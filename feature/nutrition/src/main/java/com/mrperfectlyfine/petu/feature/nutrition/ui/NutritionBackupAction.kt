package com.mrperfectlyfine.petu.feature.nutrition.ui

import com.mrperfectlyfine.petu.core.backup.BackupStateException
import com.mrperfectlyfine.petu.core.backup.BackupStateGate
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/** Capture at the UI event; provider calls remain outside short repository leases. */
internal fun CoroutineScope.launchNutritionAction(
    gate: BackupStateGate,
    onRecoveryRequired: suspend (String) -> Unit,
    action: suspend CoroutineScope.() -> Unit,
) = try {
    val generation = gate.captureCommandGeneration()
    launch {
        try {
            gate.withCommandGeneration(generation) { action() }
        } catch (blocked: BackupStateException) {
            onRecoveryRequired(blocked.message ?: "Review restored data before trying again.")
        }
    }
} catch (blocked: BackupStateException) {
    launch { onRecoveryRequired(blocked.message ?: "Review restored data before trying again.") }
}
