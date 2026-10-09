package com.example.petu.core.backup

import android.content.Context
import com.example.petu.core.common.AppError
import com.example.petu.core.common.AppResult
import com.example.petu.core.miniapp.BackupContributor
import com.example.petu.core.miniapp.BackupReadContext
import com.example.petu.core.miniapp.BackupWriteContext
import com.example.petu.core.miniapp.LegacyV1BackupImporter
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import java.util.UUID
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
    private val stateGate: BackupStateGate,
) {
    private val json = Json { ignoreUnknownKeys = true; prettyPrint = true }

    suspend fun export(
        destination: OutputStream,
        contributors: List<BackupContributor>,
        appVersionCode: Int,
        expectedGeneration: Long? = null,
    ): AppResult<Unit> = export({ destination }, contributors, appVersionCode, expectedGeneration)

    /** Opens a destination only after snapshot admission and its stale-command check. */
    suspend fun export(
        destination: () -> OutputStream,
        contributors: List<BackupContributor>,
        appVersionCode: Int,
        expectedGeneration: Long? = null,
    ): AppResult<Unit> = try {
        stateGate.withSnapshot(expectedGeneration) {
            destination().use { writeSnapshot(it, contributors, appVersionCode) }
        }
        AppResult.Success(Unit)
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (e: IllegalArgumentException) {
        AppResult.Failure(AppError.Parsing(e.message))
    } catch (e: Exception) {
        AppResult.Failure(AppError.Unexpected(e))
    }

    private suspend fun writeSnapshot(
        destination: OutputStream,
        contributors: List<BackupContributor>,
        appVersionCode: Int,
    ) {
        requireUniqueContributors(contributors)
        require(contributors.size <= MAX_DOMAINS) { "Backup contains too many domains." }
        ZipOutputStream(NonClosingOutputStream(destination)).use { zip ->
            val writeContext = ZipBackupWriteContext(zip)
            val domains = contributors.associate { contributor ->
                currentCoroutineContext().ensureActive()
                requireValidDomain(contributor.domain)
                require(contributor.version >= 1) { "Invalid backup version for ${contributor.domain}." }
                val scopedContext = ScopedBackupWriteContext(writeContext, contributor.domain)
                contributor.domain to DomainBlock(contributor.version, contributor.export(scopedContext))
            }
            currentCoroutineContext().ensureActive()
            val envelope = BackupEnvelope(BACKUP_FORMAT_VERSION, Instant.now().toString(), appVersionCode, domains)
            val bytes = json.encodeToString(BackupEnvelope.serializer(), envelope).toByteArray()
            require(bytes.size <= MAX_ENVELOPE_BYTES) { "Backup metadata is too large." }
            zip.putNextEntry(ZipEntry(ENVELOPE_ENTRY_NAME))
            zip.write(bytes)
            zip.closeEntry()
        }
    }

    /** Holds publication until every domain commits or every rollback domain is restored. */
    suspend fun import(
        source: InputStream,
        contributors: List<BackupContributor>,
        expectedGeneration: Long? = null,
    ): AppResult<Unit> =
        stateGate.withRestore(expectedGeneration) {
            if (stateGate.state.value.recoveryRequired) return@withRestore AppResult.Failure(
                AppError.Unexpected(BackupRecoveryRequiredException(stateGate.state.value.message.orEmpty())),
            )
            val directory = stateGate.recoveryDirectory
            val rollbackFile = File(directory, "backup_rollback_${UUID.randomUUID()}.zip")
            val state = ImportState { stateGate.retainRecoveryArchive(rollbackFile) }
            try {
                require(directory.mkdirs() || directory.isDirectory) { "Could not create restore recovery directory." }
                requireUniqueContributors(contributors)
                rollbackFile.outputStream().use { output ->
                    writeSnapshot(output, contributors, 0)
                    output.fd.sync()
                }
                val result = importWithoutRollback(source, contributors, state)
                currentCoroutineContext().ensureActive()
                if (result is AppResult.Failure && state.mutationStarted) {
                    rollback(rollbackFile, contributors)?.let { return@withRestore recoveryFailure(null, it) }
                } else stateGate.completeRestore()
                result
            } catch (cancelled: CancellationException) {
                if (state.mutationStarted) rollback(rollbackFile, contributors)?.let(cancelled::addSuppressed)
                throw cancelled
            } catch (failure: Exception) {
                if (state.mutationStarted) {
                    rollback(rollbackFile, contributors)?.let { return@withRestore recoveryFailure(failure, it) }
                }
                if (failure is IllegalArgumentException) AppResult.Failure(AppError.Parsing(failure.message))
                else AppResult.Failure(AppError.Unexpected(failure))
            } finally {
                if (!state.mutationStarted || !stateGate.state.value.recoveryRequired) rollbackFile.delete()
            }
        }

    /** Replays the retained pre-import archive; shell policy chooses when to invoke recovery. */
    suspend fun recoverInterruptedRestore(contributors: List<BackupContributor>): AppResult<Unit> =
        stateGate.withRestore {
            if (!stateGate.state.value.recoveryRequired) return@withRestore AppResult.Success(Unit)
            val archive = stateGate.recoveryArchive()
            if (archive == null || !archive.isFile) return@withRestore AppResult.Failure(AppError.Unexpected(
                BackupRecoveryRequiredException("The restore recovery archive is unavailable. Petu data remains paused."),
            ))
            val failure = rollback(archive, contributors)
            if (failure != null) recoveryFailure(null, failure) else {
                archive.delete()
                AppResult.Success(Unit)
            }
        }

    private suspend fun rollback(file: File, contributors: List<BackupContributor>): Throwable? =
        stateGate.withNonCancellableRestore {
            try {
                check(file.isFile) { "Restore recovery archive is unavailable." }
                val result = file.inputStream().use { importV2(it, contributors, continueOnFailure = true, isRollback = true) }
                check(result is AppResult.Success) { "Restore recovery failed: $result" }
                stateGate.completeRestore()
                null
            } catch (failure: Exception) {
                stateGate.recoveryFailed(RECOVERY_FAILED_MESSAGE)
                failure
            }
        }

    private fun recoveryFailure(original: Throwable?, rollbackFailure: Throwable): AppResult.Failure {
        original?.addSuppressed(rollbackFailure)
        return AppResult.Failure(AppError.Unexpected(BackupRecoveryRequiredException(
            RECOVERY_FAILED_MESSAGE, original ?: rollbackFailure,
        )))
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

    private suspend fun importV2(
        source: InputStream,
        contributors: List<BackupContributor>,
        state: ImportState = ImportState(),
        continueOnFailure: Boolean = false,
        isRollback: Boolean = false,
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
            if (continueOnFailure) require(contributors.all { it.domain in envelope.domains }) {
                "Restore recovery archive is missing a required domain."
            }

            // All archive-level validation happens before the first contributor is
            // allowed to replace live data. Contributors still own domain-specific
            // validation/migration, but malformed paths/versions cannot cause a
            // half-import anymore.
            val readContext = FileBackupReadContext(tempDir, isRollback)
            var restorationFailure: Exception? = null
            for (contributor in contributors) {
                val block = envelope.domains[contributor.domain] ?: continue
                val scopedContext = ScopedBackupReadContext(readContext, contributor.domain)
                currentCoroutineContext().ensureActive()
                state.startMutation()
                try {
                    contributor.import(block.data, block.version, scopedContext)
                } catch (failure: Exception) {
                    if (!continueOnFailure) throw failure
                    if (restorationFailure == null) restorationFailure = failure else restorationFailure.addSuppressed(failure)
                }
            }
            restorationFailure?.let { throw it }
            currentCoroutineContext().ensureActive()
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
        if (legacyImporters.isNotEmpty()) state.startMutation()
        val imported = legacyImporters.any { it.tryImportLegacyV1(root, NoFilesBackupReadContext) }
        return if (imported) {
            AppResult.Success(Unit)
        } else {
            AppResult.Failure(AppError.Parsing("No contributor recognized this legacy backup file."))
        }
    }

    private class NonClosingOutputStream(destination: OutputStream) : java.io.FilterOutputStream(destination) {
        override fun write(bytes: ByteArray, offset: Int, length: Int) { out.write(bytes, offset, length) }
        override fun close() { flush() }
    }

    private class ZipBackupWriteContext(private val zip: ZipOutputStream) : BackupWriteContext {
        private var entries = 0
        private var totalBytes = 0L
        override suspend fun putFile(relativePath: String, source: File) {
            val safe = normalizeRelativePath(relativePath)
            require(++entries < MAX_ZIP_ENTRIES) { "Backup contains too many files." }
            zip.putNextEntry(ZipEntry("files/$safe"))
            totalBytes += source.inputStream().use { copyLimited(it, zip, MAX_SINGLE_FILE_BYTES) }
            require(totalBytes <= MAX_TOTAL_EXTRACTED_BYTES) { "Backup expands beyond the supported size." }
            zip.closeEntry()
        }
    }

    private class FileBackupReadContext(private val root: File, override val isRollback: Boolean) : BackupReadContext {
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
        override val isRollback: Boolean get() = delegate.isRollback
        override suspend fun getFile(relativePath: String): File? =
            delegate.getFile("${normalizeRelativePath(domain)}/${normalizeRelativePath(relativePath)}")
    }

    private object NoFilesBackupReadContext : BackupReadContext {
        override suspend fun getFile(relativePath: String): File? = null
    }

    private class ImportState(private val beforeMutation: () -> Unit = {}) {
        var mutationStarted = false
            private set
        fun startMutation() {
            if (!mutationStarted) {
                beforeMutation()
                mutationStarted = true
            }
        }
    }

    private companion object {
        const val RECOVERY_FAILED_MESSAGE = "Restore failed and recovery could not finish. Petu data remains paused until recovery succeeds."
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
