package com.mrperfectlyfine.petu.core.backup

import android.app.Application
import android.content.Context
import com.mrperfectlyfine.petu.core.common.AppResult
import com.mrperfectlyfine.petu.core.miniapp.BackupContributor
import com.mrperfectlyfine.petu.core.miniapp.BackupReadContext
import com.mrperfectlyfine.petu.core.miniapp.BackupWriteContext
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import kotlinx.coroutines.*
import kotlinx.serialization.json.*
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29], manifest = Config.NONE, application = Application::class)
class BackupPublicationTest {
    private val context: Context get() = RuntimeEnvironment.getApplication()
    private val gate by lazy { BackupStateGate(context) }
    private val engine by lazy { BackupEngine(context, gate) }

    private class Store(
        override val domain: String,
        var value: String,
        private val gate: BackupStateGate,
    ) : BackupContributor {
        override val version = 1
        var afterWrite: suspend (String) -> Unit = {}
        val imported = mutableListOf<String>()
        override suspend fun export(ctx: BackupWriteContext) = gate.withStableState {
            JsonObject(mapOf("value" to JsonPrimitive(value)))
        }
        override suspend fun import(payload: JsonElement, payloadVersion: Int, ctx: BackupReadContext) =
            withContext(Dispatchers.Default) {
                gate.withStableState {
                    currentCoroutineContext().ensureActive()
                    value = payload.jsonObject.getValue("value").jsonPrimitive.content
                    imported += value
                    afterWrite(value)
                }
            }
    }

    private suspend fun archive(vararg domains: String): ByteArray = ByteArrayOutputStream().also {
        assertTrue(engine.export(it, domains.map { name -> Store(name, "incoming-$name", gate) }, 1) is AppResult.Success)
    }.toByteArray()

    @Test fun publicationWaitsForCompleteImportAndReadsCommittedData() = runBlocking {
        val data = archive("health", "other")
        val health = Store("health", "original-health", gate)
        val other = Store("other", "original-other", gate)
        val changed = CompletableDeferred<Unit>()
        val release = CompletableDeferred<Unit>()
        health.afterWrite = { if (it.startsWith("incoming")) { changed.complete(Unit); release.await() } }
        val restore = async { engine.import(ByteArrayInputStream(data), listOf(health, other)) }
        changed.await()
        val publication = async(start = CoroutineStart.UNDISPATCHED) { gate.withStableState { health.value } }
        assertFalse(publication.isCompleted)
        assertFalse(gate.state.value.isStable)
        release.complete(Unit)
        assertTrue(restore.await() is AppResult.Success)
        assertEquals("incoming-health", publication.await())
        assertTrue(gate.state.value.isStable)
        assertTrue(gate.state.value.generation > 0)
    }

    @Test fun laterDomainFailureDoesNotPublishIntermediateHealthState() = runBlocking {
        val data = archive("health", "other")
        val health = Store("health", "original-health", gate)
        val other = Store("other", "original-other", gate)
        val changed = CompletableDeferred<Unit>()
        val release = CompletableDeferred<Unit>()
        health.afterWrite = { if (it.startsWith("incoming")) { changed.complete(Unit); release.await() } }
        other.afterWrite = { if (it.startsWith("incoming")) error("later domain failed after writing") }
        val restore = async { engine.import(ByteArrayInputStream(data), listOf(health, other)) }
        changed.await()
        val publication = async(start = CoroutineStart.UNDISPATCHED) { gate.withStableState { health.value } }
        assertFalse(publication.isCompleted)
        release.complete(Unit)
        assertTrue(restore.await() is AppResult.Failure)
        assertEquals("original-health", publication.await())
        assertEquals("original-other", other.value)
        assertTrue(gate.state.value.isStable)
    }

    @Test fun cancellationRollsBackInAnActiveScopeThenStillPropagatesCancellation() = runBlocking {
        val data = archive("health", "other")
        val health = Store("health", "original-health", gate)
        val other = Store("other", "original-other", gate)
        val changed = CompletableDeferred<Unit>()
        health.afterWrite = { if (it.startsWith("incoming")) { changed.complete(Unit); awaitCancellation() } else yield() }
        var cancellationPropagated = false
        val restore = launch {
            try { engine.import(ByteArrayInputStream(data), listOf(health, other)) }
            catch (cancelled: CancellationException) { cancellationPropagated = true; throw cancelled }
        }
        changed.await()
        restore.cancelAndJoin()
        assertTrue(cancellationPropagated)
        assertEquals("original-health", health.value)
        assertEquals(listOf("incoming-health", "original-health"), health.imported)
        assertEquals(listOf("original-other"), other.imported)
        assertTrue(gate.state.value.isStable)
    }

    @Test fun rollbackFailureAttemptsEveryDomainAndKeepsJournalAndWritesBlockedAcrossRestart() = runBlocking {
        val data = archive("health", "broken", "last")
        val health = Store("health", "original-health", gate)
        val broken = Store("broken", "original-broken", gate)
        val last = Store("last", "original-last", gate)
        broken.afterWrite = { error("domain cannot finish import") }
        assertTrue(engine.import(ByteArrayInputStream(data), listOf(health, broken, last)) is AppResult.Failure)
        assertEquals("original-health", health.value)
        assertEquals(listOf("original-last"), last.imported)
        assertTrue(gate.state.value.recoveryRequired)
        val archive = gate.recoveryArchive()!!
        assertTrue(archive.isFile)
        assertTrue(archive.canonicalPath.startsWith(context.filesDir.canonicalPath))
        val restarted = BackupStateGate(context)
        assertTrue(restarted.state.value.recoveryRequired)
        var wroteNewData = false
        val blocked = runCatching { restarted.withStableState { wroteNewData = true } }.exceptionOrNull()
        assertTrue(blocked is BackupRecoveryRequiredException)
        assertFalse(wroteNewData)
        val recovered = listOf(health, broken, last).map { Store(it.domain, it.value, restarted) }
        assertTrue(BackupEngine(context, restarted).recoverInterruptedRestore(recovered) is AppResult.Success)
        assertEquals(listOf("original-health", "original-broken", "original-last"), recovered.map { it.value })
        assertFalse(restarted.state.value.recoveryRequired)
        assertFalse(archive.exists())
    }

    @Test fun detachedChildCannotReuseTheParentsExclusiveOperationLease() = runBlocking {
        val entered = CompletableDeferred<Unit>()
        lateinit var detached: Deferred<Unit>
        gate.withRestore {
            val scope = CoroutineScope(currentCoroutineContext().minusKey(Job) + SupervisorJob())
            detached = scope.async(start = CoroutineStart.UNDISPATCHED) {
                gate.withStableState { entered.complete(Unit) }
            }
            assertFalse(entered.isCompleted)
        }
        detached.await()
        assertTrue(entered.isCompleted)
    }

    @Test fun concurrentStableExchangesCanRespondWhileTheOutgoingLeaseIsHeld() = runBlocking {
        val outgoingEntered = CompletableDeferred<Unit>()
        val response = CompletableDeferred<String>()
        val outgoing = async(start = CoroutineStart.UNDISPATCHED) {
            gate.withStableState { outgoingEntered.complete(Unit); response.await() }
        }
        outgoingEntered.await()
        val incoming = async(start = CoroutineStart.UNDISPATCHED) {
            gate.withStableState { response.complete("acknowledged") }
        }
        assertTrue(incoming.isCompleted)
        assertEquals("acknowledged", outgoing.await())
        incoming.await()
        Unit
    }

    @Test fun exportSnapshotWaitsForExistingWritesAndExcludesNewWritesAcrossDomains() = runBlocking {
        val releaseWrite = CompletableDeferred<Unit>()
        val oldWrite = async(start = CoroutineStart.UNDISPATCHED) { gate.withStableState { releaseWrite.await() } }
        val snapshotEntered = CompletableDeferred<Unit>()
        val releaseSnapshot = CompletableDeferred<Unit>()
        val first = Store("health", "original-health", gate)
        val contributor = object : BackupContributor by first {
            override suspend fun export(ctx: BackupWriteContext): JsonElement {
                snapshotEntered.complete(Unit)
                releaseSnapshot.await()
                return first.export(ctx)
            }
        }
        val snapshot = async(start = CoroutineStart.UNDISPATCHED) {
            engine.export(ByteArrayOutputStream(), listOf(contributor, Store("other", "original-other", gate)), 1)
        }
        assertFalse(snapshotEntered.isCompleted)
        val newWrite = async(start = CoroutineStart.UNDISPATCHED) { gate.withStableState { first.value = "new-write" } }
        assertFalse(newWrite.isCompleted)
        assertTrue(gate.state.value.isStable)
        releaseWrite.complete(Unit)
        oldWrite.await()
        snapshotEntered.await()
        assertFalse(newWrite.isCompleted)
        releaseSnapshot.complete(Unit)
        assertTrue(snapshot.await() is AppResult.Success)
        newWrite.await()
        assertEquals("new-write", first.value)
    }

    @Test fun aQueuedPreRestoreCommandCannotWriteCommittedDataAndGenerationSurvivesRestart() = runBlocking {
        val captured = gate.captureCommandGeneration()
        val data = archive("health")
        val health = Store("health", "original", gate)
        val changed = CompletableDeferred<Unit>()
        val release = CompletableDeferred<Unit>()
        health.afterWrite = { if (it.startsWith("incoming")) { changed.complete(Unit); release.await() } }
        val restore = async { engine.import(ByteArrayInputStream(data), listOf(health)) }
        changed.await()
        assertTrue(runCatching { gate.captureCommandGeneration() }.exceptionOrNull() is BackupRecoveryRequiredException)
        val queued = async(start = CoroutineStart.UNDISPATCHED) {
            runCatching { gate.withStableState(expectedGeneration = captured) { health.value = "stale-command" } }
        }
        assertFalse(queued.isCompleted)
        release.complete(Unit)
        assertTrue(restore.await() is AppResult.Success)
        assertTrue(queued.await().exceptionOrNull() is BackupStaleCommandException)
        assertEquals("incoming-health", health.value)
        val restarted = BackupStateGate(context)
        assertEquals(gate.captureCommandGeneration(), restarted.captureCommandGeneration())
        assertTrue(runCatching { restarted.withStableState(captured) {} }.exceptionOrNull() is BackupStaleCommandException)
    }

    @Test fun commandContextDoesNotBlockRestoreDuringProviderCallAndFencesTheResultWrite() = runBlocking {
        val captured = gate.captureCommandGeneration()
        val providerEntered = CompletableDeferred<Unit>()
        val releaseProvider = CompletableDeferred<Unit>()
        var value = "original"
        val command = async(start = CoroutineStart.UNDISPATCHED) {
            runCatching {
                gate.withCommandGeneration(captured) {
                    gate.withStableState { value = "claimed" }
                    providerEntered.complete(Unit)
                    releaseProvider.await()
                    withContext(Dispatchers.Default) { gate.withStableState { value = "obsolete-result" } }
                }
            }
        }
        providerEntered.await()
        gate.withRestore { value = "restored" }
        releaseProvider.complete(Unit)
        assertTrue(command.await().exceptionOrNull() is BackupStaleCommandException)
        assertEquals("restored", value)
    }

    @Test fun anAdmittedCommandCanCompleteItsNestedWriteWhileRestoreWaitsForIt() = runBlocking {
        val captured = gate.captureCommandGeneration()
        val admitted = CompletableDeferred<Unit>()
        val release = CompletableDeferred<Unit>()
        var value = "original"
        val command = async(start = CoroutineStart.UNDISPATCHED) {
            gate.withCommandGeneration(captured) {
                gate.withStableState {
                    admitted.complete(Unit)
                    release.await()
                    assertEquals("An admitted writer must not observe the future import epoch", captured, gate.state.value.generation)
                    gate.withStableState { value = "command-finished" }
                }
            }
        }
        admitted.await()
        val restore = async(start = CoroutineStart.UNDISPATCHED) { gate.withRestore { assertEquals("command-finished", value) } }
        assertFalse(restore.isCompleted)
        release.complete(Unit)
        command.await()
        restore.await()
        assertTrue(gate.state.value.isStable)
    }

    @Test fun cancelledExclusiveWaitReleasesAdmissionWithoutCancellingAnExistingWriter() = runBlocking {
        val release = CompletableDeferred<Unit>()
        val writer = async(start = CoroutineStart.UNDISPATCHED) { gate.withStableState { release.await() } }
        val restore = launch(start = CoroutineStart.UNDISPATCHED) { gate.withRestore { error("must not enter") } }
        assertTrue(gate.state.value.restoring)
        restore.cancelAndJoin()
        assertTrue(gate.state.value.isStable)
        release.complete(Unit)
        writer.await()
        gate.withStableState {}
    }

    @Test fun staleExportAndImportSelectionsAreRejectedBeforeAnyDomainMutation() = runBlocking {
        val captured = gate.captureCommandGeneration()
        val data = archive("health")
        val health = Store("health", "original", gate)
        gate.withRestore {}
        assertTrue(engine.export(ByteArrayOutputStream(), listOf(health), 1, captured) is AppResult.Failure)
        assertTrue(runCatching { engine.import(ByteArrayInputStream(data), listOf(health), captured) }.exceptionOrNull() is BackupStaleCommandException)
        assertEquals("original", health.value)
        assertTrue(health.imported.isEmpty())
    }

    @Test fun rollbackAndRecoveryContextsAreDistinctFromNormalImportAndReachScopedContributors() = runBlocking {
        val data = archive("health", "other")
        val contexts = mutableListOf<Boolean>()
        val health = Store("health", "original-health", gate)
        val observing = object : BackupContributor by health {
            override suspend fun import(payload: JsonElement, payloadVersion: Int, ctx: BackupReadContext) {
                contexts += ctx.isRollback
                health.import(payload, payloadVersion, ctx)
            }
        }
        val other = Store("other", "original-other", gate)
        other.afterWrite = { if (it.startsWith("incoming")) error("later failure") }
        assertTrue(engine.import(ByteArrayInputStream(data), listOf(observing, other)) is AppResult.Failure)
        assertEquals(listOf(false, true), contexts)
        assertEquals("original-health", health.value)
    }

    @Test fun staleOrRecoveryBlockedExportNeverOpensItsDestination() = runBlocking {
        val captured = gate.captureCommandGeneration()
        var opened = 0
        val destination = { opened++; ByteArrayOutputStream() }
        gate.withRestore {}
        assertTrue(engine.export(destination, emptyList(), 1, captured) is AppResult.Failure)
        assertEquals(0, opened)
        val file = java.io.File(gate.recoveryDirectory, "backup_rollback_00000000-0000-0000-0000-000000000001.zip")
        file.parentFile!!.mkdirs()
        file.writeText("recovery fixture")
        gate.retainRecoveryArchive(file)
        assertTrue(engine.export(destination, emptyList(), 1) is AppResult.Failure)
        assertEquals(0, opened)
    }

    @Test fun exportOpensItsDestinationOnlyAfterAdmittedWritersDrainAndClosesItOnce() = runBlocking {
        val release = CompletableDeferred<Unit>()
        val writer = async(start = CoroutineStart.UNDISPATCHED) { gate.withStableState { release.await() } }
        var opened = 0
        var closed = 0
        val bytes = object : ByteArrayOutputStream() { override fun close() { closed++; super.close() } }
        val snapshot = async(start = CoroutineStart.UNDISPATCHED) {
            engine.export({ opened++; bytes }, emptyList(), 1)
        }
        assertEquals(0, opened)
        release.complete(Unit)
        writer.await()
        assertTrue(snapshot.await() is AppResult.Success)
        assertEquals(1, opened)
        assertEquals(1, closed)
        assertTrue(bytes.size() > 0)
    }

    @Test fun cancellationWhileExportWaitsDoesNotOpenOrLeakTheDestinationOrAdmission() = runBlocking {
        val release = CompletableDeferred<Unit>()
        val writer = async(start = CoroutineStart.UNDISPATCHED) { gate.withStableState { release.await() } }
        var opened = false
        val snapshot = launch(start = CoroutineStart.UNDISPATCHED) {
            engine.export({ opened = true; ByteArrayOutputStream() }, emptyList(), 1)
        }
        snapshot.cancelAndJoin()
        assertFalse(opened)
        release.complete(Unit)
        writer.await()
        gate.withStableState {}
    }

    @Test fun exportCancellationPropagatesWithoutCreatingARecoveryRequirement() = runBlocking {
        val source = Store("health", "original", gate)
        val contributor = object : BackupContributor by source {
            override suspend fun export(ctx: BackupWriteContext): JsonElement { throw CancellationException("cancel export") }
        }
        assertTrue(runCatching { engine.export(ByteArrayOutputStream(), listOf(contributor), 1) }.exceptionOrNull() is CancellationException)
        assertTrue(gate.state.value.isStable)
    }
}
