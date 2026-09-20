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
import java.io.BufferedInputStream
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.io.PushbackInputStream
import java.time.Instant
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Writes/reads the zip envelope described in docs/super-app/02-data-and-backup.md.
 * Feature-agnostic: it only knows [BackupContributor], never a concrete mini-app.
 *
 * Imports are deliberately bounded and path-safe because a backup is user-selected
 * external input. The engine never trusts ZIP entry names, archive sizes, or domain
 * versions merely because Petu normally produced them.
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
        requireUniqueContributors(contributors)
        ZipOutputStream(destination).use { zip ->
            val writeContext = ZipBackupWriteContext(zip)
            val domains = contributors.associate { contributor ->
                requireValidDomain(contributor.domain)
                require(contributor.version >= 1) { "Invalid backup version for ${contributor.domain}." }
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
    } catch (e: IllegalArgumentException) {
        AppResult.Failure(AppError.Parsing(e.message))
    } catch (e: Exception) {
        AppResult.Failure(AppError.Unexpected(e))
    }

    /**
     * Detects legacy (pre-v2, bare-JSON) backups without buffering a whole ZIP in
     * memory. Legacy JSON is still bounded so selecting a huge unrelated file cannot
     * exhaust the process heap.
     */
    suspend fun import(
        source: InputStream,
        contributors: List<BackupContributor>,
    ): AppResult<Unit> {
        val rollbackFile = File(context.cacheDir, "backup_rollback_${System.nanoTime()}.zip")
        val state = ImportState()
        return try {
            requireUniqueContributors(contributors)

            // Refuse to mutate live data unless Petu can first snapshot the complete
            // current state. If a later contributor fails, this archive is replayed
            // to return every already-imported domain (and its files) to the state
            // it had before the restore began.
            val rollbackResult = rollbackFile.outputStream().use {
                export(it, contributors, appVersionCode = 0)
            }
            if (rollbackResult is AppResult.Failure) {
                return AppResult.Failure(
                    AppError.Unexpected(
                        IllegalStateException("Could not stage current data before restore: ${rollbackResult.error}"),
                    ),
                )
            }

            val result = importWithoutRollback(source, contributors, state)
            if (result is AppResult.Failure && state.mutationStarted) {
                restoreRollback(rollbackFile, contributors, null)
            }
            result
        } catch (e: IllegalArgumentException) {
            if (state.mutationStarted) restoreRollback(rollbackFile, contributors, e)
            AppResult.Failure(AppError.Parsing(e.message))
        } catch (e: Exception) {
            if (state.mutationStarted) restoreRollback(rollbackFile, contributors, e)
            AppResult.Failure(AppError.Unexpected(e))
        } finally {
            rollbackFile.delete()
        }
    }

    private suspend fun importWithoutRollback(
        source: InputStream,
        contributors: List<BackupContributor>,
        state: ImportState,
    ): AppResult<Unit> {
        val input = PushbackInputStream(BufferedInputStream(source), ZIP_MAGIC.size)
        val prefix = ByteArray(ZIP_MAGIC.size)
        val count = input.read(prefix)
        if (count > 0) input.unread(prefix, 0, count)
        return if (count == ZIP_MAGIC.size && prefix.contentEquals(ZIP_MAGIC)) {
            importV2(input, contributors, state)
        } else {
            importLegacyV1(readLimited(input, MAX_LEGACY_JSON_BYTES), contributors, state)
        }
    }

    private suspend fun restoreRollback(
        rollbackFile: File,
        contributors: List<BackupContributor>,
        originalFailure: Throwable?,
    ) {
        if (!rollbackFile.isFile) return
        runCatching {
            rollbackFile.inputStream().use { importV2(it, contributors) }
        }.onFailure { rollbackFailure ->
            originalFailure?.addSuppressed(rollbackFailure)
        }
    }

    private suspend fun importV2(
        source: InputStream,
        contributors: List<BackupContributor>,
        state: ImportState = ImportState(),
    ): AppResult<Unit> {
        val tempDir = File(context.cacheDir, "backup_import_${System.nanoTime()}").apply {
            require(mkdirs() || isDirectory) { "Could not create backup staging directory." }
        }
        return try {
            var envelopeJson: String? = null
            var entryCount = 0
            var extractedBytes = 0L
            val seenEntries = mutableSetOf<String>()

            ZipInputStream(source).use { zip ->
                var entry = zip.nextEntry
                while (entry != null) {
                    entryCount++
                    require(entryCount <= MAX_ZIP_ENTRIES) { "Backup contains too many files." }
                    val name = normalizeArchivePath(entry.name)
                    require(seenEntries.add(name)) { "Backup contains duplicate entry: $name" }

                    when {
                        name == ENVELOPE_ENTRY_NAME -> {
                            require(!entry.isDirectory) { "$ENVELOPE_ENTRY_NAME must be a file." }
                            envelopeJson = readLimited(zip, MAX_ENVELOPE_BYTES).decodeToString()
                        }
                        entry.isDirectory -> {
                            require(name == "files" || name.startsWith("files/")) {
                                "Unexpected directory in backup: $name"
                            }
                        }
                        else -> {
                            require(name.startsWith("files/")) { "Unexpected file in backup: $name" }
                            val outFile = safeChild(tempDir, name)
                            outFile.parentFile?.let { parent ->
                                require(parent.mkdirs() || parent.isDirectory) { "Could not create backup staging path." }
                            }
                            outFile.outputStream().use { out ->
                                val copied = copyLimited(zip, out, MAX_SINGLE_FILE_BYTES)
                                extractedBytes += copied
                                require(extractedBytes <= MAX_TOTAL_EXTRACTED_BYTES) {
                                    "Backup expands beyond the supported size."
                                }
                            }
                        }
                    }
                    zip.closeEntry()
                    entry = zip.nextEntry
                }
            }

            val envelope = json.decodeFromString(
                BackupEnvelope.serializer(),
                requireNotNull(envelopeJson) { "Archive has no $ENVELOPE_ENTRY_NAME entry." },
            )
            validateEnvelope(envelope, contributors)

            // All archive-level validation happens before the first contributor is
            // allowed to replace live data. Contributors still own domain-specific
            // validation/migration, but malformed paths/versions cannot cause a
            // half-import anymore.
            val readContext = FileBackupReadContext(tempDir)
            for (contributor in contributors) {
                val block = envelope.domains[contributor.domain] ?: continue
                val scopedContext = ScopedBackupReadContext(readContext, contributor.domain)
                state.mutationStarted = true
                contributor.import(block.data, block.version, scopedContext)
            }
            AppResult.Success(Unit)
        } finally {
            tempDir.deleteRecursively()
        }
    }

    private fun validateEnvelope(envelope: BackupEnvelope, contributors: List<BackupContributor>) {
        require(envelope.formatVersion == BACKUP_FORMAT_VERSION) {
            "Unsupported backup format ${envelope.formatVersion}; expected $BACKUP_FORMAT_VERSION."
        }
        require(envelope.domains.size <= MAX_DOMAINS) { "Backup contains too many domains." }
        val byDomain = contributors.associateBy { it.domain }
        envelope.domains.forEach { (domain, block) ->
            requireValidDomain(domain)
            require(block.version >= 1) { "Invalid payload version for $domain." }
            byDomain[domain]?.let { contributor ->
                require(block.version <= contributor.version) {
                    "Backup domain $domain is version ${block.version}, newer than this app supports (${contributor.version})."
                }
            }
        }
    }

    private suspend fun importLegacyV1(
        bytes: ByteArray,
        contributors: List<BackupContributor>,
        state: ImportState,
    ): AppResult<Unit> {
        val root = json.parseToJsonElement(bytes.decodeToString())
        if (root !is JsonObject) {
            return AppResult.Failure(AppError.Parsing("Legacy backup file is not a JSON object."))
        }
        val legacyImporters = contributors.filterIsInstance<LegacyV1BackupImporter>()
        if (legacyImporters.isNotEmpty()) state.mutationStarted = true
        val imported = legacyImporters.any { it.tryImportLegacyV1(root, NoFilesBackupReadContext) }
        return if (imported) {
            AppResult.Success(Unit)
        } else {
            AppResult.Failure(AppError.Parsing("No contributor recognized this legacy backup file."))
        }
    }

    private class ZipBackupWriteContext(private val zip: ZipOutputStream) : BackupWriteContext {
        override suspend fun putFile(relativePath: String, source: File) {
            val safe = normalizeRelativePath(relativePath)
            zip.putNextEntry(ZipEntry("files/$safe"))
            source.inputStream().use { it.copyTo(zip) }
            zip.closeEntry()
        }
    }

    private class FileBackupReadContext(private val root: File) : BackupReadContext {
        override suspend fun getFile(relativePath: String): File? {
            val safe = normalizeRelativePath(relativePath)
            val file = safeChild(root, "files/$safe")
            return if (file.isFile) file else null
        }
    }

    private class ScopedBackupWriteContext(
        private val delegate: BackupWriteContext,
        private val domain: String,
    ) : BackupWriteContext {
        override suspend fun putFile(relativePath: String, source: File) {
            delegate.putFile("${normalizeRelativePath(domain)}/${normalizeRelativePath(relativePath)}", source)
        }
    }

    private class ScopedBackupReadContext(
        private val delegate: BackupReadContext,
        private val domain: String,
    ) : BackupReadContext {
        override suspend fun getFile(relativePath: String): File? =
            delegate.getFile("${normalizeRelativePath(domain)}/${normalizeRelativePath(relativePath)}")
    }

    private object NoFilesBackupReadContext : BackupReadContext {
        override suspend fun getFile(relativePath: String): File? = null
    }

    private data class ImportState(var mutationStarted: Boolean = false)

    private companion object {
        const val ENVELOPE_ENTRY_NAME = "backup.json"
        const val MAX_ZIP_ENTRIES = 512
        const val MAX_DOMAINS = 64
        const val MAX_ENVELOPE_BYTES = 4 * 1024 * 1024
        const val MAX_LEGACY_JSON_BYTES = 16 * 1024 * 1024
        const val MAX_SINGLE_FILE_BYTES = 128L * 1024 * 1024
        const val MAX_TOTAL_EXTRACTED_BYTES = 1024L * 1024 * 1024
        val ZIP_MAGIC = byteArrayOf('P'.code.toByte(), 'K'.code.toByte(), 3, 4)

        fun requireUniqueContributors(contributors: List<BackupContributor>) {
            val domains = contributors.map { it.domain }
            require(domains.size == domains.distinct().size) { "Duplicate backup contributor domain." }
            domains.forEach(::requireValidDomain)
        }

        fun requireValidDomain(domain: String) {
            require(domain.matches(Regex("[a-z0-9][a-z0-9_-]{0,39}"))) { "Invalid backup domain: $domain" }
        }

        fun normalizeArchivePath(path: String): String {
            require(path.isNotBlank() && '\\' !in path && !path.startsWith('/')) { "Unsafe backup path." }
            val parts = path.split('/').filter { it.isNotEmpty() }
            require(parts.isNotEmpty() && parts.none { it == "." || it == ".." }) { "Unsafe backup path." }
            return parts.joinToString("/")
        }

        fun normalizeRelativePath(path: String): String {
            val normalized = normalizeArchivePath(path)
            require(normalized != ENVELOPE_ENTRY_NAME) { "Reserved backup path." }
            return normalized
        }

        fun safeChild(root: File, relativePath: String): File {
            val rootPath = root.canonicalFile
            val child = File(rootPath, normalizeArchivePath(relativePath)).canonicalFile
            require(child.path.startsWith(rootPath.path + File.separator)) { "Backup path escapes staging directory." }
            return child
        }

        fun readLimited(input: InputStream, maxBytes: Int): ByteArray {
            val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
            val out = java.io.ByteArrayOutputStream(minOf(maxBytes, 64 * 1024))
            var total = 0
            while (true) {
                val read = input.read(buffer)
                if (read < 0) break
                total += read
                require(total <= maxBytes) { "Backup metadata is too large." }
                out.write(buffer, 0, read)
            }
            return out.toByteArray()
        }

        fun copyLimited(input: InputStream, output: OutputStream, maxBytes: Long): Long {
            val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
            var total = 0L
            while (true) {
                val read = input.read(buffer)
                if (read < 0) break
                total += read
                require(total <= maxBytes) { "Backup file exceeds the supported size." }
                output.write(buffer, 0, read)
            }
            return total
        }
    }
}
