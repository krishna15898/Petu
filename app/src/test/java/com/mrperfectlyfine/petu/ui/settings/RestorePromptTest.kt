package com.mrperfectlyfine.petu.ui.settings

import android.app.Application
import android.os.Looper
import androidx.lifecycle.ViewModelStore
import com.mrperfectlyfine.petu.core.backup.BackupContributorRegistry
import com.mrperfectlyfine.petu.core.backup.BackupEngine
import com.mrperfectlyfine.petu.core.backup.BackupStability
import com.mrperfectlyfine.petu.core.backup.BackupStateGate
import com.mrperfectlyfine.petu.core.backup.BackupRecoveryRequiredException
import java.io.IOException
import java.util.zip.ZipException
import com.mrperfectlyfine.petu.core.common.AppError
import com.mrperfectlyfine.petu.core.common.AppResult
import com.mrperfectlyfine.petu.core.ui.feedback.ActionFeedback
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.kotlin.*
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29], manifest = Config.NONE, application = Application::class)
class RestorePromptTest {
    @Test fun interruptedRestoreWaitsForOwnerAndFailedRecoveryDoesNotReplay() = runBlocking {
        val engine = mock<BackupEngine>()
        whenever(engine.recoverInterruptedRestore(any())).thenReturn(AppResult.Failure(AppError.Parsing("Test recovery failure")))
        fixture(engine) { vm ->
            shadowOf(Looper.getMainLooper()).idle()
            verify(engine, never()).recoverInterruptedRestore(any())
            assertTrue(vm.state.value.stability.recoveryRequired)
            vm.recoverPreviousData()
            awaitRecovery(vm)
            assertNotNull(vm.state.value.error)
            assertTrue(vm.state.value.stability.recoveryRequired)
            shadowOf(Looper.getMainLooper()).idle()
            verify(engine, times(1)).recoverInterruptedRestore(any())
            vm.recoverPreviousData()
            awaitRecovery(vm)
            verify(engine, times(2)).recoverInterruptedRestore(any())
        }
    }

    @Test fun explicitSuccessfulRecoveryRequestsEditorBackStackReset() = runBlocking {
        val engine = mock<BackupEngine>()
        whenever(engine.recoverInterruptedRestore(any())).thenReturn(AppResult.Success(Unit))
        fixture(engine) { vm ->
            vm.recoverPreviousData()
            awaitRecovery(vm)
            assertEquals(RestoreEffect.DataReplaced, withTimeout(1_000) { vm.effects.first() })
            verify(engine, times(1)).recoverInterruptedRestore(any())
        }
    }

    @Test fun missingRecoveryArchiveExplainsWhyRecoveryCannotContinue() = runBlocking {
        val message = "Petu couldn't find its saved recovery archive. Recovery can't continue; editing and sharing stay paused."
        val engine = mock<BackupEngine>()
        whenever(engine.recoverInterruptedRestore(any())).thenReturn(AppResult.Failure(
            AppError.Unexpected(BackupRecoveryRequiredException(message)),
        ))
        fixture(engine) { vm ->
            vm.recoverPreviousData()
            awaitRecovery(vm)
            assertEquals(message, vm.state.value.error)
            assertTrue(vm.state.value.stability.recoveryRequired)
        }
    }

    @Test fun temporaryStorageFailureRetainsPauseAndShowsExplicitTryAgainGuidance() = runBlocking {
        val engine = mock<BackupEngine>()
        whenever(engine.recoverInterruptedRestore(any())).thenReturn(AppResult.Failure(
            AppError.Unexpected(BackupRecoveryRequiredException("Recovery failed", IOException("Synthetic read failure"))),
        ))
        fixture(engine) { vm ->
            vm.recoverPreviousData()
            awaitRecovery(vm)
            assertTrue(vm.state.value.error.orEmpty().contains("Try again when device storage is available"))
            assertTrue(vm.state.value.error.orEmpty().contains("Editing and sharing stay paused"))
            assertTrue(vm.state.value.stability.recoveryRequired)
            verify(engine, times(1)).recoverInterruptedRestore(any())
        }
    }

    @Test fun corruptArchiveDoesNotSuggestThatWaitingForStorageWillRepairIt() = runBlocking {
        val message = "Restore failed and recovery could not finish. Petu data remains paused until recovery succeeds."
        val engine = mock<BackupEngine>()
        whenever(engine.recoverInterruptedRestore(any())).thenReturn(AppResult.Failure(
            AppError.Unexpected(BackupRecoveryRequiredException(message, ZipException("Synthetic corrupt ZIP"))),
        ))
        fixture(engine) { vm ->
            vm.recoverPreviousData()
            awaitRecovery(vm)
            assertEquals(message, vm.state.value.error)
            assertTrue(vm.state.value.stability.recoveryRequired)
        }
    }

    private suspend fun fixture(engine: BackupEngine, check: suspend (RestoreViewModel) -> Unit) {
        val gate = mock<BackupStateGate>()
        whenever(gate.state).thenReturn(MutableStateFlow(BackupStability(recoveryRequired = true)))
        val contributors = mock<BackupContributorRegistry>()
        whenever(contributors.all).thenReturn(emptyList())
        val vm = RestoreViewModel(gate, engine, contributors, ActionFeedback())
        val store = ViewModelStore().apply { put("restore", vm) }
        try { check(vm) } finally { store.clear() }
    }

    private fun awaitRecovery(vm: RestoreViewModel) {
        val deadline = System.nanoTime() + 10_000_000_000L
        while (vm.state.value.recovering && System.nanoTime() < deadline) {
            shadowOf(Looper.getMainLooper()).idle()
            Thread.sleep(5)
        }
        shadowOf(Looper.getMainLooper()).idle()
        assertFalse("Recovery did not finish", vm.state.value.recovering)
    }
}
