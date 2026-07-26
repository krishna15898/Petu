package com.example.petu.core.backup

import android.content.Context
import com.example.petu.core.common.AppError
import com.example.petu.core.common.AppResult
import com.example.petu.core.miniapp.BackupContributor
import com.example.petu.core.miniapp.BackupReadContext
import com.example.petu.core.miniapp.BackupWriteContext
import com.example.petu.core.miniapp.LegacyV1BackupImporter
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.time.Instant
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Writes/reads the zip envelope described in docs/super-app/02-data-and-backup.md.
 * Feature-agnostic: it only knows [BackupContributor], never a concrete mini-app.
 */
@Singleton
class BackupEngine @Inject constructor(
    @param:ApplicationContext private val context: Context,
) {
    private val json = Json { ignoreUnknownKeys = true; prettyPrint = true }

    suspend fun export(
        destination: OutputStream,
        contributors: List<BackupContributor>,
        appVersionCode: Int,
    ): AppResult<Unit> = try {
        ZipOutputStream(destination).use { zip ->
            val writeContext = ZipBackupWriteContext(zip)
            val domains = contributors.associate { contributor ->
                val scopedContext = ScopedBackupWriteContext(writeContext, contributor.domain)
                contributor.domain to DomainBlock(
                    version = contributor.version,
                    data = contributor.export(scopedContext),
                )
            }
            val envelope = BackupEnvelope(
                formatVersion = BACKUP_FORMAT_VERSION,
                exportDate = Instant.now().toString(),
                appVersionCode = appVersionCode,
                domains = domains,
            )
            zip.putNextEntry(ZipEntry(ENVELOPE_ENTRY_NAME))
            zip.write(json.encodeToString(BackupEnvelope.serializer(), envelope).toByteArray())
            zip.closeEntry()
        }
        AppResult.Success(Unit)
    } catch (e: Exception) {
        AppResult.Failure(AppError.Unexpected(e))
    }

    /**
     * Detects legacy (pre-v2, bare-JSON) backups automatically - only a v2 zip
     * archive has the "PK" magic bytes at the start of the stream.
     */
    suspend fun import(
        source: InputStream,
        contributors: List<BackupContributor>,
    ): AppResult<Unit> {
        val bytes = source.readBytes()
        return try {
            if (looksLikeZip(bytes)) {
                importV2(bytes, contributors)
            } else {
                importLegacyV1(bytes, contributors)
            }
        } catch (e: Exception) {
            AppResult.Failure(AppError.Unexpected(e))
        }
    }

    private suspend fun importV2(zipBytes: ByteArray, contributors: List<BackupContributor>): AppResult<Unit> {
        val tempDir = File(context.cacheDir, "backup_import_${System.currentTimeMillis()}").apply { mkdirs() }
        return try {
            var envelopeJson: String? = null
            ZipInputStream(zipBytes.inputStream()).use { zip ->
                var entry = zip.nextEntry
                while (entry != null) {
                    if (entry.name == ENVELOPE_ENTRY_NAME) {
                        envelopeJson = zip.readBytes().decodeToString()
                    } else if (!entry.isDirectory) {
                        val outFile = File(tempDir, entry.name)
                        outFile.parentFile?.mkdirs()
                        outFile.outputStream().use { out -> zip.copyTo(out) }
                    }
                    zip.closeEntry()
                    entry = zip.nextEntry
                }
            }
            val envelope = json.decodeFromString(
                BackupEnvelope.serializer(),
                requireNotNull(envelopeJson) { "Archive has no $ENVELOPE_ENTRY_NAME entry." },
            )
            val readContext = FileBackupReadContext(tempDir)
            for (contributor in contributors) {
                val block = envelope.domains[contributor.domain] ?: continue
                val scopedContext = ScopedBackupReadContext(readContext, contributor.domain)
                contributor.import(block.data, block.version, scopedContext)
            }
            AppResult.Success(Unit)
        } finally {
            tempDir.deleteRecursively()
        }
    }

    private suspend fun importLegacyV1(bytes: ByteArray, contributors: List<BackupContributor>): AppResult<Unit> {
        val root = json.parseToJsonElement(bytes.decodeToString())
        if (root !is JsonObject) {
            return AppResult.Failure(AppError.Parsing("Legacy backup file is not a JSON object."))
        }
        val readContext = NoFilesBackupReadContext
        val imported = contributors
            .filterIsInstance<LegacyV1BackupImporter>()
            .any { it.tryImportLegacyV1(root, readContext) }
        return if (imported) {
            AppResult.Success(Unit)
        } else {
            AppResult.Failure(AppError.Parsing("No contributor recognized this legacy backup file."))
        }
    }

    private fun looksLikeZip(bytes: ByteArray): Boolean =
        bytes.size >= 2 && bytes[0] == 'P'.code.toByte() && bytes[1] == 'K'.code.toByte()

    private class ZipBackupWriteContext(private val zip: ZipOutputStream) : BackupWriteContext {
        override suspend fun putFile(relativePath: String, source: File) {
            zip.putNextEntry(ZipEntry("files/$relativePath"))
            source.inputStream().use { it.copyTo(zip) }
            zip.closeEntry()
        }
    }

    private class FileBackupReadContext(private val root: File) : BackupReadContext {
        override suspend fun getFile(relativePath: String): File? {
            val file = File(root, "files/$relativePath")
            return if (file.exists()) file else null
        }
    }

    /**
     * Prefixes every path with the owning contributor's domain (`files/<domain>/...`
     * on write), so contributors write plain relative paths ("images/x.jpg") without
     * each one having to remember to namespace itself, and can never collide with
     * another domain's files.
     */
    private class ScopedBackupWriteContext(
        private val delegate: BackupWriteContext,
        private val domain: String,
    ) : BackupWriteContext {
        override suspend fun putFile(relativePath: String, source: File) {
            delegate.putFile("$domain/$relativePath", source)
        }
    }

    private class ScopedBackupReadContext(
        private val delegate: BackupReadContext,
        private val domain: String,
    ) : BackupReadContext {
        override suspend fun getFile(relativePath: String): File? = delegate.getFile("$domain/$relativePath")
    }

    /** Legacy v1 backups never carried files (no image support). */
    private object NoFilesBackupReadContext : BackupReadContext {
        override suspend fun getFile(relativePath: String): File? = null
    }

    private companion object {
        const val ENVELOPE_ENTRY_NAME = "backup.json"
    }
}
