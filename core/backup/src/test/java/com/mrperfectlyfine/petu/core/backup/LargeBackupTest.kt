package com.mrperfectlyfine.petu.core.backup

import android.app.Application
import com.mrperfectlyfine.petu.core.common.AppResult
import com.mrperfectlyfine.petu.core.miniapp.BackupContributor
import com.mrperfectlyfine.petu.core.miniapp.BackupReadContext
import com.mrperfectlyfine.petu.core.miniapp.BackupWriteContext
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.security.MessageDigest
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29], manifest = Config.NONE, application = Application::class)
class LargeBackupTest {
    private val context: Application get() = RuntimeEnvironment.getApplication()
    private val gate by lazy { BackupStateGate(context) }
    private val engine by lazy { BackupEngine(context, gate) }
    private val json = Json

    private class Store(
        override val domain: String,
        var data: JsonElement = JsonNull,
        var file: String? = null,
        var failOnce: Boolean = false,
    ) : BackupContributor {
        override val version = 7
        val rollbackFlags = mutableListOf<Boolean>()
        override suspend fun export(ctx: BackupWriteContext): JsonElement {
            file?.let { contents ->
                val source = File.createTempFile("large-backup", ".txt")
                try {
                    source.writeText(contents)
                    ctx.putFile("attachment.txt", source)
                } finally { source.delete() }
            }
            return data
        }
        override suspend fun import(payload: JsonElement, payloadVersion: Int, ctx: BackupReadContext) {
            rollbackFlags += ctx.isRollback
            assertEquals(version, payloadVersion)
            data = payload
            file = ctx.getFile("attachment.txt")?.readText()
            if (failOnce) {
                failOnce = false
                error("Synthetic failure after mutation")
            }
        }
    }

    // More than the old 4 MiB envelope limit, including UTF-8 and JSON escaping.
    private fun largeData(): JsonElement = JsonObject(mapOf("history" to JsonPrimitive("Payment ₹55\n\"meal\" ".repeat(220_000))))

    private suspend fun export(stores: List<Store>): ByteArray {
        val bytes = ByteArrayOutputStream()
        val result = engine.export(bytes, stores, 42)
        assertTrue("Export failed: $result", result is AppResult.Success)
        return bytes.toByteArray()
    }

    private fun entries(bytes: ByteArray): Map<String, ByteArray> = buildMap {
        ZipInputStream(ByteArrayInputStream(bytes)).use { zip ->
            var entry = zip.nextEntry
            while (entry != null) {
                put(entry.name, zip.readBytes())
                zip.closeEntry()
                entry = zip.nextEntry
            }
        }
    }

    private fun archive(entries: Map<String, ByteArray>): ByteArray = ByteArrayOutputStream().also { bytes ->
        ZipOutputStream(bytes).use { zip ->
            entries.forEach { (name, data) ->
                zip.putNextEntry(ZipEntry(name))
                zip.write(data)
                zip.closeEntry()
            }
        }
    }.toByteArray()

    private fun envelope(entries: Map<String, ByteArray>): BackupEnvelope =
        json.decodeFromString(BackupEnvelope.serializer(), entries.getValue("backup.json").decodeToString())

    private fun Map<String, ByteArray>.withEnvelope(value: BackupEnvelope) =
        this + ("backup.json" to json.encodeToString(BackupEnvelope.serializer(), value).toByteArray())

    private fun assertNoStagingFiles() {
        assertTrue(context.cacheDir.listFiles().orEmpty().none {
            it.name.startsWith("backup_export_") || it.name.startsWith("backup_import_")
        })
    }

    @Test fun largeEncryptedArchiveRestoresEveryRecordAndAttachment() = runBlocking {
        val original = Store("finance", largeData(), "Synthetic attachment")
        assertTrue(original.data.toString().toByteArray().size > 4 * 1024 * 1024)
        val encrypted = ByteArrayOutputStream()
        val crypto = BackupCrypto()
        val result = engine.export(crypto.encryptingStream(encrypted, "synthetic-password"), listOf(original), 42)
        assertTrue("Export failed: $result", result is AppResult.Success)
        val plain = crypto.decryptingOrPlain(ByteArrayInputStream(encrypted.toByteArray()), "synthetic-password").use { it.readBytes() }
        val files = entries(plain)
        assertEquals(3, envelope(files).formatVersion)
        assertTrue(files.getValue("backup.json").size < 1024)
        assertTrue(files.getValue("payloads/finance.json").size > 4 * 1024 * 1024)
        val restored = Store("finance")
        val imported = engine.import(ByteArrayInputStream(plain), listOf(restored))
        assertTrue("Import failed: $imported", imported is AppResult.Success)
        assertEquals(original.data, restored.data)
        assertEquals(original.file, restored.file)
        assertNoStagingFiles()
    }

    @Test fun manyModerateDomainsSpillWhenTheirCombinedMetadataGrows() = runBlocking {
        val stores = (1..24).map { Store("domain$it", JsonPrimitive("x".repeat(200_000))) }
        val files = entries(export(stores))
        assertTrue(files.getValue("backup.json").size < 2 * 1024 * 1024)
        assertEquals(3, envelope(files).formatVersion)
        val restored = stores.map { Store(it.domain) }
        assertTrue(engine.import(ByteArrayInputStream(archive(files)), restored) is AppResult.Success)
        assertEquals(stores.map { it.data }, restored.map { it.data })
    }

    @Test fun smallArchivesStayV2AndHistoricalInlineV2StillImports() = runBlocking {
        val files = entries(export(listOf(Store("finance", JsonPrimitive("small")))))
        assertEquals(setOf("backup.json"), files.keys)
        assertEquals(2, envelope(files).formatVersion)
        val historical = """{"formatVersion":2,"exportDate":"2026-10-01T00:00:00Z","appVersionCode":1,"domains":{"finance":{"version":7,"data":{"saved":"old"}}}}"""
        val restored = Store("finance")
        assertTrue(engine.import(ByteArrayInputStream(archive(mapOf("backup.json" to historical.toByteArray()))), listOf(restored)) is AppResult.Success)
        assertEquals(Json.parseToJsonElement("""{"saved":"old"}"""), restored.data)
    }

    @Test fun corruptOrAmbiguousPayloadsNeverReachAnyContributor() = runBlocking {
        val files = entries(export(listOf(Store("first", JsonPrimitive("valid")), Store("finance", JsonPrimitive("x".repeat(300_000))))))
        val original = envelope(files)
        val block = original.domains.getValue("finance")
        fun changed(value: DomainBlock): Map<String, ByteArray> = files.withEnvelope(original.copy(domains = original.domains + ("finance" to value)))
        val invalidJson = "not JSON".toByteArray()
        val invalidHash = MessageDigest.getInstance("SHA-256").digest(invalidJson).joinToString("") { "%02x".format(it) }
        val cases = listOf(
            files - "payloads/finance.json",
            files + ("payloads/finance.json" to "tampered".toByteArray()),
            changed(block.copy(dataBytes = block.dataBytes!! + 1)),
            changed(block.copy(dataSha256 = "0".repeat(64))),
            changed(block.copy(dataFile = "payloads/first.json")),
            changed(block.copy(dataFile = "../escape.json")),
            changed(block.copy(data = JsonPrimitive("ambiguous"))),
            changed(block.copy(dataBytes = 64L * 1024 * 1024 + 1)),
            changed(block.copy(version = 8)),
            files + ("payloads/unused.json" to "null".toByteArray()),
            files.withEnvelope(original.copy(formatVersion = 2)),
            changed(block.copy(dataBytes = invalidJson.size.toLong(), dataSha256 = invalidHash)) + ("payloads/finance.json" to invalidJson),
        )
        for ((index, malformed) in cases.withIndex()) {
            val first = Store("first", JsonPrimitive("unchanged"))
            val finance = Store("finance", JsonPrimitive("unchanged"))
            val result = engine.import(ByteArrayInputStream(archive(malformed)), listOf(first, finance))
            assertTrue("Malformed case $index: $result", result is AppResult.Failure)
            assertTrue("Case $index mutated first domain", first.rollbackFlags.isEmpty())
            assertTrue("Case $index mutated finance", finance.rollbackFlags.isEmpty())
            assertFalse(gate.state.value.recoveryRequired)
            assertNoStagingFiles()
        }
    }

    @Test fun oversizedPayloadIsRejectedWhileExtractingBeforeMutation() = runBlocking {
        val bytes = ByteArrayOutputStream()
        ZipOutputStream(bytes).use { zip ->
            zip.putNextEntry(ZipEntry("payloads/finance.json"))
            val buffer = ByteArray(1024 * 1024)
            repeat(65) { zip.write(buffer) }
            zip.closeEntry()
        }
        val store = Store("finance")
        assertTrue(engine.import(ByteArrayInputStream(bytes.toByteArray()), listOf(store)) is AppResult.Failure)
        assertTrue(store.rollbackFlags.isEmpty())
        assertNoStagingFiles()
    }

    @Test fun aggregateRecordAndEnvelopeLimitsStillRejectBeforeMutation() = runBlocking {
        val domains = listOf("finance", "nutrition", "period").associateWith { domain ->
            DomainBlock(7, JsonNull, "payloads/$domain.json", 50L * 1024 * 1024, "0".repeat(64))
        }
        val files = domains.keys.associate { "payloads/$it.json" to "null".toByteArray() }
            .withEnvelope(BackupEnvelope(3, "2026-10-01T00:00:00Z", 1, domains))
        val store = Store("finance")
        val result = engine.import(ByteArrayInputStream(archive(files)), listOf(store))
        assertEquals(com.mrperfectlyfine.petu.core.common.AppError.Parsing("Backup record data exceeds the supported size."),
            (result as AppResult.Failure).error)
        val oversizedEnvelope = archive(mapOf("backup.json" to ByteArray(4 * 1024 * 1024 + 1) { ' '.code.toByte() }))
        assertTrue(engine.import(ByteArrayInputStream(oversizedEnvelope), listOf(store)) is AppResult.Failure)
        assertTrue(store.rollbackFlags.isEmpty())
        assertNoStagingFiles()
    }

    @Test fun largeLiveStateRollsBackAfterLaterDomainFails() = runBlocking {
        val incoming = export(listOf(Store("finance", JsonPrimitive("replacement")), Store("nutrition", JsonPrimitive("replacement"))))
        val finance = Store("finance", largeData(), "Old attachment")
        val previous = finance.data
        val nutrition = Store("nutrition", JsonPrimitive("old meal"), failOnce = true)
        val result = engine.import(ByteArrayInputStream(incoming), listOf(finance, nutrition))
        assertTrue(result is AppResult.Failure)
        assertEquals(previous, finance.data)
        assertEquals("Old attachment", finance.file)
        assertEquals(JsonPrimitive("old meal"), nutrition.data)
        assertEquals(listOf(false, true), finance.rollbackFlags)
        assertEquals(listOf(false, true), nutrition.rollbackFlags)
        assertFalse(gate.state.value.recoveryRequired)
        assertTrue(gate.recoveryDirectory.listFiles().orEmpty().none { it.extension == "zip" })
        assertNoStagingFiles()
    }

    @Test fun restartRecoveryReadsLargeSnapshotAndClearsJournalOnlyAfterSuccess() = runBlocking {
        val previous = largeData()
        val snapshot = export(listOf(Store("finance", previous)))
        val saved = File(gate.recoveryDirectory, "backup_rollback_00000000-0000-0000-0000-000000000001.zip")
        saved.parentFile!!.mkdirs()
        saved.writeBytes(snapshot)
        gate.retainRecoveryArchive(saved)
        val abandonedImport = File(context.cacheDir, "backup_import_123").apply { mkdirs() }
        File(abandonedImport, "synthetic.txt").writeText("interrupted staging")
        val restartedGate = BackupStateGate(context)
        assertTrue(restartedGate.state.value.recoveryRequired)
        val restored = Store("finance", JsonPrimitive("partially imported"))
        assertTrue(BackupEngine(context, restartedGate).recoverInterruptedRestore(listOf(restored)) is AppResult.Success)
        assertEquals(previous, restored.data)
        assertEquals(listOf(true), restored.rollbackFlags)
        assertFalse(restartedGate.state.value.recoveryRequired)
        assertFalse(saved.exists())
        assertFalse(abandonedImport.exists())
        assertNoStagingFiles()
    }

    @Test fun nextBackupClearsAbandonedStagingWhilePreservingUnrelatedFiles() = runBlocking {
        val abandonedExport = File(context.cacheDir, "backup_export_00000000-0000-0000-0000-000000000001")
            .apply { mkdirs() }
        File(abandonedExport, "synthetic.json").writeText("interrupted staging")
        val orphanRollback = File(gate.recoveryDirectory, "backup_rollback_00000000-0000-0000-0000-000000000002.zip")
            .apply {
                parentFile!!.mkdirs()
                writeText("uncommitted rollback")
            }
        val unrelated = File(context.cacheDir, "retained_cache").apply { writeText("unrelated") }

        export(listOf(Store("finance", JsonPrimitive("synthetic finance"))))

        assertFalse(abandonedExport.exists())
        assertFalse(orphanRollback.exists())
        assertEquals("unrelated", unrelated.readText())
    }
}
