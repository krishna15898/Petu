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

/**
 * Backup export -> import round-trip, per 05-roadmap.md's verification strategy
 * ("backup round-trip" under P10's CI additions). [BackupEngine]'s only real
 * Android-framework dependency is [Context.getCacheDir] (used to stage an import's
 * unzipped files) - mocking just that keeps this a fast JVM unit test instead of
 * needing an instrumented/Robolectric run.
 */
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

    /** A minimal contributor that round-trips one JSON field plus one file. */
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

    @Test
    fun `export then import restores the same JSON payload, version, and file for each domain`() = runBlocking {
        val exportSide = listOf(
            FakeContributor(domain = "todo", version = 3, exportedNote = "hello todo", exportedFileContent = "todo file contents"),
            FakeContributor(domain = "notes", version = 1, exportedNote = "hello notes", exportedFileContent = "notes file contents"),
        )
        val archive = ByteArrayOutputStream()

        val exportResult = engine.export(archive, exportSide, appVersionCode = 42)
        assertTrue("export failed: $exportResult", exportResult is AppResult.Success)

        // Fresh instances stand in for the app being wiped and reinstalled before import.
        val importSide = listOf(
            FakeContributor(domain = "todo", version = 0, exportedNote = "", exportedFileContent = ""),
            FakeContributor(domain = "notes", version = 0, exportedNote = "", exportedFileContent = ""),
        )
        val importResult = engine.import(ByteArrayInputStream(archive.toByteArray()), importSide)
        assertTrue("import failed: $importResult", importResult is AppResult.Success)

        val todo = importSide.first { it.domain == "todo" }
        assertEquals("hello todo", todo.importedNote)
        assertEquals(3, todo.importedPayloadVersion)
        assertEquals("todo file contents", todo.importedFileContent)

        val notes = importSide.first { it.domain == "notes" }
        assertEquals("hello notes", notes.importedNote)
        assertEquals(1, notes.importedPayloadVersion)
        assertEquals("notes file contents", notes.importedFileContent)
    }

    @Test
    fun `import skips domains that have no matching contributor on the importing side`() = runBlocking {
        val archive = ByteArrayOutputStream()
        engine.export(
            archive,
            listOf(FakeContributor(domain = "todo", version = 1, exportedNote = "n", exportedFileContent = "f")),
            appVersionCode = 1,
        )

        // Nothing errors even though the importing side has no "todo" contributor.
        val result = engine.import(ByteArrayInputStream(archive.toByteArray()), emptyList())

        assertTrue(result is AppResult.Success)
    }
}
