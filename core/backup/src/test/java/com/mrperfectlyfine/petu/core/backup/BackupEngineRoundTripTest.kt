package com.mrperfectlyfine.petu.core.backup

import android.app.Application
import android.content.Context
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.mockito.kotlin.any
import com.mrperfectlyfine.petu.core.common.AppResult
import com.mrperfectlyfine.petu.core.miniapp.BackupContributor
import com.mrperfectlyfine.petu.core.miniapp.BackupReadContext
import com.mrperfectlyfine.petu.core.miniapp.BackupWriteContext
import com.mrperfectlyfine.petu.core.miniapp.LegacyV1BackupImporter
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.mockito.kotlin.mock
import org.mockito.kotlin.whenever
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29], manifest = Config.NONE, application = Application::class)
class BackupEngineRoundTripTest {

    @get:Rule
    val cacheFolder = TemporaryFolder()

    private lateinit var engine: BackupEngine

    @Before
    fun setUp() {
        val context = mock<Context>()
        whenever(context.cacheDir).thenReturn(cacheFolder.root)
        whenever(context.filesDir).thenReturn(cacheFolder.root)
        val application: Context = RuntimeEnvironment.getApplication()
        whenever(context.getSharedPreferences(any(), any())).thenAnswer {
            application.getSharedPreferences(it.getArgument(0), it.getArgument(1))
        }
        engine = BackupEngine(context, BackupStateGate(context))
    }

    private class FakeContributor(
        override val domain: String,
        override val version: Int,
        private val exportedNote: String,
        private val exportedFileContent: String,
        override val restoresProfileIdentity: Boolean = false,
        private val importOrder: MutableList<String>? = null,
    ) : BackupContributor {
        var importedNote: String? = null
        var importedPayloadVersion: Int? = null
        var importedFileContent: String? = null

        override suspend fun export(ctx: BackupWriteContext): JsonElement {
            val tempFile = File.createTempFile("fake", ".txt").apply { writeText(exportedFileContent) }
            ctx.putFile("payload.txt", tempFile)
            tempFile.delete()
            return JsonObject(mapOf("note" to JsonPrimitive(exportedNote)))
        }

        override suspend fun import(payload: JsonElement, payloadVersion: Int, ctx: BackupReadContext) {
            importOrder?.add(domain)
            importedNote = (payload as JsonObject)["note"]?.jsonPrimitive?.content
            importedPayloadVersion = payloadVersion
            importedFileContent = ctx.getFile("payload.txt")?.readText()
        }
    }

    private class StatefulContributor(
        override val domain: String,
        var current: String,
        private val failOnImport: Boolean = false,
    ) : BackupContributor {
        override val version: Int = 1
        override suspend fun export(ctx: BackupWriteContext): JsonElement =
            JsonObject(mapOf("value" to JsonPrimitive(current)))

        override suspend fun import(payload: JsonElement, payloadVersion: Int, ctx: BackupReadContext) {
            if (failOnImport) error("simulated contributor failure")
            current = (payload as JsonObject).getValue("value").jsonPrimitive.content
        }
    }

    @Test
    fun `export then import restores the same JSON payload, version, and file for each domain`() = runBlocking {
        val exportSide = listOf(
            FakeContributor("finance", 3, "hello spend", "spend file contents"),
            FakeContributor("nutrition", 1, "hello meal", "meal file contents"),
        )
        val archive = ByteArrayOutputStream()
        assertTrue(engine.export(archive, exportSide, appVersionCode = 42) is AppResult.Success)

        val importSide = listOf(
            FakeContributor("finance", 3, "", ""),
            FakeContributor("nutrition", 1, "", ""),
        )
        val result = engine.import(ByteArrayInputStream(archive.toByteArray()), importSide)
        assertTrue("import failed: $result", result is AppResult.Success)

        val spend = importSide.first { it.domain == "finance" }
        assertEquals("hello spend", spend.importedNote)
        assertEquals(3, spend.importedPayloadVersion)
        assertEquals("spend file contents", spend.importedFileContent)
    }

    @Test
    fun `restore profile before partner consent regardless of app display order`() = runBlocking {
        val order = mutableListOf<String>()
        val apps = listOf(
            FakeContributor("period", 1, "", "", importOrder = order),
            FakeContributor("finance", 1, "", "", restoresProfileIdentity = true, importOrder = order),
        )
        val archive = ByteArrayOutputStream()
        assertTrue(engine.export(archive, apps, 1) is AppResult.Success)
        assertTrue(engine.import(ByteArrayInputStream(archive.toByteArray()), apps) is AppResult.Success)
        assertEquals(listOf("finance", "period"), order)
    }

    @Test
    fun `plain ZIP from short provider chunks restores JSON and files rather than taking legacy parsing`() = runBlocking {
        val archive = ByteArrayOutputStream()
        assertTrue(engine.export(archive, listOf(FakeContributor("finance", 3, "provider spend", "provider image")), 1) is AppResult.Success)
        for (zeroBeforeChunk in listOf(false, true)) {
            val restored = FakeContributor("finance", 3, "", "")
            val result = engine.import(ChunkedBackupInputStream(archive.toByteArray(), zeroBeforeChunk), listOf(restored))
            assertTrue("import failed: $result", result is AppResult.Success)
            assertEquals("provider spend", restored.importedNote)
            assertEquals("provider image", restored.importedFileContent)
        }
    }

    @Test
    fun `encrypted ZIP from short provider chunks decrypts and restores actual domain files`() = runBlocking {
        val crypto = BackupCrypto()
        val archive = ByteArrayOutputStream()
        assertTrue(engine.export(
            crypto.encryptingStream(archive, "synthetic8"),
            listOf(FakeContributor("finance", 3, "encrypted spend", "encrypted image")), 1,
        ) is AppResult.Success)
        val restored = FakeContributor("finance", 3, "", "")
        val result = crypto.decryptingOrPlain(ChunkedBackupInputStream(archive.toByteArray(), true), "synthetic8").use {
            engine.import(it, listOf(restored))
        }
        assertTrue("import failed: $result", result is AppResult.Success)
        assertEquals("encrypted spend", restored.importedNote)
        assertEquals("encrypted image", restored.importedFileContent)
    }

    @Test
    fun `incomplete ZIP probe at EOF refuses the input before a domain changes`() = runBlocking {
        val restored = FakeContributor("finance", 3, "original", "original file")
        val result = engine.import(ChunkedBackupInputStream(byteArrayOf('P'.code.toByte(), 'K'.code.toByte(), 3), true), listOf(restored))
        assertTrue(result is AppResult.Failure)
        assertEquals(null, restored.importedNote)
        assertEquals(null, restored.importedFileContent)
    }

    @Test
    fun `import skips domains that have no matching contributor`() = runBlocking {
        val archive = ByteArrayOutputStream()
        val olderDomains = listOf(
            FakeContributor("finance", 1, "retained spend", "retained file"),
            FakeContributor("todo", 99, "old task", "old task file"),
            FakeContributor("notes", 99, "old note", "old note file"),
            FakeContributor("investments", 99, "old asset", "old asset file"),
        )
        assertTrue(engine.export(archive, olderDomains, 1) is AppResult.Success)
        val retained = FakeContributor("finance", 1, "new export", "new file")
        assertTrue(engine.import(ByteArrayInputStream(archive.toByteArray()), listOf(retained)) is AppResult.Success)
        assertEquals("retained spend", retained.importedNote)
        assertEquals("retained file", retained.importedFileContent)
        val newArchive = ByteArrayOutputStream()
        assertTrue(engine.export(newArchive, listOf(retained), 1) is AppResult.Success)
        val entries = mutableListOf<String>()
        java.util.zip.ZipInputStream(ByteArrayInputStream(newArchive.toByteArray())).use { zip ->
            var entry = zip.nextEntry
            while (entry != null) {
                entries += entry.name
                if (entry.name == "backup.json") {
                    val envelope = kotlinx.serialization.json.Json.decodeFromString(BackupEnvelope.serializer(), zip.readBytes().decodeToString())
                    assertEquals(setOf("finance"), envelope.domains.keys)
                }
                zip.closeEntry()
                entry = zip.nextEntry
            }
        }
        assertEquals(setOf("files/finance/payload.txt", "backup.json"), entries.toSet())
    }

    @Test
    fun `a later contributor failure rolls earlier domains back to their pre-import state`() = runBlocking {
        val archive = ByteArrayOutputStream()
        engine.export(
            archive,
            listOf(
                StatefulContributor("first", "incoming-first"),
                StatefulContributor("second", "incoming-second"),
            ),
            appVersionCode = 1,
        )

        val first = StatefulContributor("first", "original-first")
        val second = StatefulContributor("second", "original-second", failOnImport = true)

        val result = engine.import(ByteArrayInputStream(archive.toByteArray()), listOf(first, second))

        assertTrue(result is AppResult.Failure)
        assertEquals("original-first", first.current)
        assertEquals("original-second", second.current)
    }

    @Test
    fun `zip slip entry is rejected before it can escape the staging directory`() = runBlocking {
        val archive = ByteArrayOutputStream()
        ZipOutputStream(archive).use { zip ->
            zip.putNextEntry(ZipEntry("../escape.txt"))
            zip.write("owned".toByteArray())
            zip.closeEntry()
            zip.putNextEntry(ZipEntry("backup.json"))
            zip.write("""{"formatVersion":2,"exportDate":"2026-09-20T00:00:00Z","appVersionCode":1,"domains":{}}""".toByteArray())
            zip.closeEntry()
        }

        val escaped = File(cacheFolder.root, "escape.txt")
        val result = engine.import(ByteArrayInputStream(archive.toByteArray()), emptyList())

        assertTrue(result is AppResult.Failure)
        assertFalse(escaped.exists())
    }

    @Test
    fun `future backup format is rejected before contributors are invoked`() = runBlocking {
        val archive = ByteArrayOutputStream()
        ZipOutputStream(archive).use { zip ->
            zip.putNextEntry(ZipEntry("backup.json"))
            zip.write("""{"formatVersion":999,"exportDate":"2026-09-20T00:00:00Z","appVersionCode":1,"domains":{"todo":{"version":1,"data":{"note":"x"}}}}""".toByteArray())
            zip.closeEntry()
        }
        val contributor = FakeContributor("todo", 1, "", "")

        val result = engine.import(ByteArrayInputStream(archive.toByteArray()), listOf(contributor))

        assertTrue(result is AppResult.Failure)
        assertEquals(null, contributor.importedNote)
    }

    @Test
    fun `bare legacy import restores every recognized slice and continues past true and false importers`() = runBlocking {
        val visited = mutableListOf<String>()
        class LegacySlice(
            override val domain: String,
            private val legacyKey: String,
            var value: JsonElement = JsonPrimitive("before"),
        ) : BackupContributor, LegacyV1BackupImporter {
            override val version = 1
            override suspend fun export(ctx: BackupWriteContext): JsonElement = value
            override suspend fun import(payload: JsonElement, payloadVersion: Int, ctx: BackupReadContext) {
                value = payload
            }
            override suspend fun tryImportLegacyV1(root: JsonObject, ctx: BackupReadContext): Boolean {
                visited += domain
                value = root[legacyKey] ?: return false
                return true
            }
        }
        val nutrition = LegacySlice("nutrition", "meals")
        val shell = LegacySlice("shell", "userModelSelection")
        val before = LegacySlice("before", "notPresent")
        val middle = LegacySlice("middle", "notPresent")
        val after = LegacySlice("after", "notPresent")
        val ordinary = StatefulContributor("finance", "unchanged")
        val root = Json.parseToJsonElement(
            """{"backupVersion":1,"exportDate":"2026-10-09T00:00:00Z","meals":[{"id":1}],"targets":[],"userModelSelection":"retired/legacy-import-owner-choice"}""",
        ) as JsonObject

        val result = engine.import(ByteArrayInputStream(root.toString().toByteArray()),
            listOf(before, nutrition, middle, shell, after, ordinary))

        assertTrue(result is AppResult.Success)
        assertEquals(listOf("before", "nutrition", "middle", "shell", "after"), visited)
        assertEquals(root.getValue("meals"), nutrition.value)
        assertEquals("retired/legacy-import-owner-choice", shell.value.jsonPrimitive.content)
        listOf(before, middle, after).forEach { assertEquals(JsonPrimitive("before"), it.value) }
        assertEquals("unchanged", ordinary.current)
    }

    @Test
    fun `export rejects duplicate contributor domains instead of silently overwriting one`() = runBlocking {
        val result = engine.export(
            ByteArrayOutputStream(),
            listOf(FakeContributor("todo", 1, "a", "a"), FakeContributor("todo", 1, "b", "b")),
            1,
        )
        assertTrue(result is AppResult.Failure)
    }
}
