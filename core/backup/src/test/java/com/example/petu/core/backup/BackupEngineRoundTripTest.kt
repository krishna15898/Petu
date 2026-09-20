package com.example.petu.core.backup

import android.content.Context
import com.example.petu.core.common.AppResult
import com.example.petu.core.miniapp.BackupContributor
import com.example.petu.core.miniapp.BackupReadContext
import com.example.petu.core.miniapp.BackupWriteContext
import kotlinx.coroutines.runBlocking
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

class BackupEngineRoundTripTest {

    @get:Rule
    val cacheFolder = TemporaryFolder()

    private lateinit var engine: BackupEngine

    @Before
    fun setUp() {
        val context = mock<Context>()
        whenever(context.cacheDir).thenReturn(cacheFolder.root)
        engine = BackupEngine(context)
    }

    private class FakeContributor(
        override val domain: String,
        override val version: Int,
        private val exportedNote: String,
        private val exportedFileContent: String,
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
            FakeContributor("todo", 3, "hello todo", "todo file contents"),
            FakeContributor("notes", 1, "hello notes", "notes file contents"),
        )
        val archive = ByteArrayOutputStream()
        assertTrue(engine.export(archive, exportSide, appVersionCode = 42) is AppResult.Success)

        val importSide = listOf(
            FakeContributor("todo", 3, "", ""),
            FakeContributor("notes", 1, "", ""),
        )
        val result = engine.import(ByteArrayInputStream(archive.toByteArray()), importSide)
        assertTrue("import failed: $result", result is AppResult.Success)

        val todo = importSide.first { it.domain == "todo" }
        assertEquals("hello todo", todo.importedNote)
        assertEquals(3, todo.importedPayloadVersion)
        assertEquals("todo file contents", todo.importedFileContent)
    }

    @Test
    fun `import skips domains that have no matching contributor`() = runBlocking {
        val archive = ByteArrayOutputStream()
        engine.export(archive, listOf(FakeContributor("todo", 1, "n", "f")), 1)
        assertTrue(engine.import(ByteArrayInputStream(archive.toByteArray()), emptyList()) is AppResult.Success)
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
    fun `export rejects duplicate contributor domains instead of silently overwriting one`() = runBlocking {
        val result = engine.export(
            ByteArrayOutputStream(),
            listOf(FakeContributor("todo", 1, "a", "a"), FakeContributor("todo", 1, "b", "b")),
            1,
        )
        assertTrue(result is AppResult.Failure)
    }
}
