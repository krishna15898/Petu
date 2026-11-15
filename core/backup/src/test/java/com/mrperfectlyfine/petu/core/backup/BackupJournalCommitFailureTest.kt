package com.mrperfectlyfine.petu.core.backup

import android.app.Application
import android.content.Context
import android.content.SharedPreferences
import com.mrperfectlyfine.petu.core.common.AppResult
import com.mrperfectlyfine.petu.core.common.AppError
import com.mrperfectlyfine.petu.core.miniapp.BackupContributor
import com.mrperfectlyfine.petu.core.miniapp.BackupReadContext
import com.mrperfectlyfine.petu.core.miniapp.BackupWriteContext
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.mockito.kotlin.*
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/** SharedPreferences may update memory before a failed disk commit is reported. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29], manifest = Config.NONE, application = Application::class)
class BackupJournalCommitFailureTest {
    @get:Rule val files = TemporaryFolder()

    private class MarkerCommitFailures(private val preferences: SharedPreferences) : SharedPreferences by preferences {
        var failedRetains = 0
        var failedRemovals = 0
        override fun edit(): SharedPreferences.Editor {
            val editor = preferences.edit()
            return object : SharedPreferences.Editor by editor {
                var removedArchive = false
                var retainedArchive = false
                override fun putString(key: String, value: String?): SharedPreferences.Editor {
                    editor.putString(key, value)
                    if (key == "archive" && value != null) retainedArchive = true
                    return this
                }
                override fun putBoolean(key: String, value: Boolean): SharedPreferences.Editor {
                    editor.putBoolean(key, value)
                    return this
                }
                override fun remove(key: String): SharedPreferences.Editor {
                    editor.remove(key)
                    if (key == "archive") removedArchive = true
                    return this
                }
                override fun commit(): Boolean {
                    val result = editor.commit()
                    // SharedPreferences updates memory before reporting a disk commit failure.
                    if (retainedArchive && failedRetains > 0) { failedRetains--; return false }
                    if (removedArchive && failedRemovals > 0) { failedRemovals--; return false }
                    return result
                }
            }
        }
    }

    private fun fixture(name: String): Pair<Context, MarkerCommitFailures> {
        val application: Context = RuntimeEnvironment.getApplication()
        val preferences = MarkerCommitFailures(application.getSharedPreferences(name, 0))
        preferences.edit().clear().commit()
        val context = mock<Context>()
        whenever(context.filesDir).thenReturn(files.root)
        whenever(context.cacheDir).thenReturn(files.root)
        whenever(context.getSharedPreferences(any(), any())).thenReturn(preferences)
        return context to preferences
    }

    private class ValueContributor(var value: String) : BackupContributor {
        override val domain = "fixture"
        override val version = 1
        var imports = 0
        override suspend fun export(ctx: BackupWriteContext): JsonElement = JsonPrimitive(value)
        override suspend fun import(payload: JsonElement, payloadVersion: Int, ctx: BackupReadContext) {
            imports++
            value = payload.jsonPrimitive.content
        }
    }

    private suspend fun archive(engine: BackupEngine): ByteArray = ByteArrayOutputStream().also {
        assertTrue(engine.export(it, listOf(ValueContributor("replacement")), 1) is AppResult.Success)
    }.toByteArray()

    @Test fun failedMarkerRemovalMustNotForgetAnExistingRecoveryArchive() {
        val (context, preferences) = fixture("journal_clear_failure_fixture")
        val gate = BackupStateGate(context)
        val archive = File(gate.recoveryDirectory, "backup_rollback_00000000-0000-0000-0000-000000000001.zip")
        archive.parentFile!!.mkdirs()
        archive.writeText("synthetic recovery fixture")
        gate.retainRecoveryArchive(archive)
        preferences.failedRemovals = 1
        assertTrue(runCatching { gate.completeRestore() }.isFailure)
        gate.recoveryFailed("Compensating recovery failed")
        assertTrue(gate.state.value.recoveryRequired)
        assertTrue(archive.exists())
        assertEquals(archive, gate.recoveryArchive())
        val restarted = BackupStateGate(context)
        assertTrue(restarted.state.value.recoveryRequired)
        assertEquals(archive, restarted.recoveryArchive())
    }

    @Test fun failedFirstRetainClearsTheUncertainMarkerBeforeReturningUnmodifiedData() = runBlocking {
        val (context, preferences) = fixture("journal_retain_failure_fixture")
        val gate = BackupStateGate(context)
        val engine = BackupEngine(context, gate)
        val input = archive(engine)
        val contributor = ValueContributor("before")
        preferences.failedRetains = 1

        assertTrue(engine.import(ByteArrayInputStream(input), listOf(contributor)) is AppResult.Failure)
        assertEquals(0, contributor.imports)
        assertEquals("before", contributor.value)
        assertFalse(gate.state.value.recoveryRequired)
        assertNull(gate.recoveryArchive())
        assertTrue(gate.recoveryDirectory.listFiles().orEmpty().isEmpty())

        assertTrue(preferences.edit().putBoolean("later_success", true).commit())
        val restarted = BackupStateGate(context)
        assertFalse(restarted.state.value.recoveryRequired)
        assertNull(restarted.recoveryArchive())
    }

    @Test fun failedFirstRetainAndCleanupKeepARecoverablePreImportArchiveAcrossRestart() = runBlocking {
        val (context, preferences) = fixture("journal_retain_and_clear_failure_fixture")
        val gate = BackupStateGate(context)
        val engine = BackupEngine(context, gate)
        val input = archive(engine)
        val contributor = ValueContributor("before")
        preferences.failedRetains = 1
        preferences.failedRemovals = 1

        val result = engine.import(ByteArrayInputStream(input), listOf(contributor))
        assertTrue(result is AppResult.Failure)
        val cause = ((result as AppResult.Failure).error as AppError.Unexpected).cause
        assertTrue(cause.message.orEmpty().contains("save restore recovery state"))
        assertTrue(cause.suppressed.single().message.orEmpty().contains("finish restore recovery state"))
        assertEquals(0, contributor.imports)
        assertEquals("before", contributor.value)
        assertTrue(gate.state.value.recoveryRequired)
        val retained = gate.recoveryArchive()!!
        assertTrue(retained.isFile)

        assertTrue(preferences.edit().putBoolean("later_success", true).commit())
        val restarted = BackupStateGate(context)
        assertTrue(restarted.state.value.recoveryRequired)
        assertEquals(retained, restarted.recoveryArchive())
        assertTrue(BackupEngine(context, restarted).recoverInterruptedRestore(listOf(contributor)) is AppResult.Success)
        assertEquals(1, contributor.imports)
        assertEquals("before", contributor.value)
        assertFalse(restarted.state.value.recoveryRequired)
        assertFalse(retained.exists())
    }
}
