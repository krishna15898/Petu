package com.mrperfectlyfine.petu.core.backup

import android.content.Context
import com.mrperfectlyfine.petu.core.common.AppError
import com.mrperfectlyfine.petu.core.common.AppResult
import com.mrperfectlyfine.petu.core.common.PetuDiagnostics
import com.mrperfectlyfine.petu.core.miniapp.BackupContributor
import com.mrperfectlyfine.petu.core.miniapp.BackupReadContext
import com.mrperfectlyfine.petu.core.miniapp.BackupWriteContext
import com.mrperfectlyfine.petu.core.miniapp.LegacyV1BackupImporter
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import java.util.UUID
import kotlinx.serialization.json.Json
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.encodeToStream
import kotlinx.serialization.json.decodeFromStream
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.io.PushbackInputStream
import java.nio.file.Files
import java.time.Instant
import java.security.DigestOutputStream
import java.security.MessageDigest
import java.util.Locale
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
@OptIn(ExperimentalSerializationApi::class)
class BackupEngine @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val stateGate: BackupStateGate,
) {
    private val json = Json { ignoreUnknownKeys = true }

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
            deleteAbandonedStaging()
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
        val tempDir = File(context.cacheDir, "backup_export_${UUID.randomUUID()}")
        require(tempDir.mkdirs()) { "Could not create backup staging directory." }
        try {
            ZipOutputStream(NonClosingOutputStream(destination)).use { zip ->
                val writeContext = ZipBackupWriteContext(zip)
                val domains = linkedMapOf<String, DomainBlock>()
                var inlineBytes = 0L
                var payloadBytes = 0L
                for (contributor in contributors) {
                    currentCoroutineContext().ensureActive()
                    require(contributor.version >= 1) { "Invalid backup version for ${contributor.domain}." }
                    val block = exportDomain(contributor, writeContext, tempDir, MAX_INLINE_TOTAL_BYTES - inlineBytes)
                    val size = block.dataBytes ?: encodedPayloadSize(block.data)
                    payloadBytes += size
                    require(payloadBytes <= MAX_TOTAL_PAYLOAD_BYTES) { "Backup record data exceeds the supported size." }
                    if (block.dataFile == null) inlineBytes += size
                    domains[contributor.domain] = block
                }
                currentCoroutineContext().ensureActive()
                // Keep small archives readable by older apps. Only externalized
                // payloads require the new format; per-feature schemas are unchanged.
                val format = if (domains.values.any { it.dataFile != null }) BACKUP_FORMAT_VERSION else EMBEDDED_BACKUP_FORMAT_VERSION
                val envelope = BackupEnvelope(format, Instant.now().toString(), appVersionCode, domains)
                val bytes = json.encodeToString(BackupEnvelope.serializer(), envelope).toByteArray()
                require(bytes.size <= MAX_ENVELOPE_BYTES) { "Backup metadata is too large." }
                zip.putNextEntry(ZipEntry(ENVELOPE_ENTRY_NAME))
                zip.write(bytes)
                zip.closeEntry()
            }
        } finally {
            tempDir.deleteRecursively()
        }
    }

    private suspend fun exportDomain(
        contributor: BackupContributor,
        context: ZipBackupWriteContext,
        tempDir: File,
        inlineBudget: Long,
    ): DomainBlock {
        val payload = contributor.export(ScopedBackupWriteContext(context, contributor.domain))
        val file = File(tempDir, "${contributor.domain}.json")
        try {
            val digest = MessageDigest.getInstance("SHA-256")
            val size = file.outputStream().use { raw ->
                val bounded = PayloadOutputStream(DigestOutputStream(raw, digest))
                json.encodeToStream(JsonElement.serializer(), payload, bounded)
                bounded.flush()
                bounded.bytesWritten
            }
            if (size <= minOf(MAX_INLINE_DOMAIN_BYTES, inlineBudget)) return DomainBlock(contributor.version, payload)
            val path = payloadPath(contributor.domain)
            context.putPayload(path, file)
            return DomainBlock(contributor.version, JsonNull, path, size, digest.digest().hex())
        } finally {
            file.delete()
        }
    }

    private fun encodedPayloadSize(payload: JsonElement): Long {
        val counter = PayloadOutputStream(object : OutputStream() {
            override fun write(value: Int) = Unit
            override fun write(bytes: ByteArray, offset: Int, length: Int) = Unit
        })
        json.encodeToStream(JsonElement.serializer(), payload, counter)
        return counter.bytesWritten
    }

    /** Holds publication until every domain commits or every rollback domain is restored. */
    suspend fun import(
        source: InputStream,
        contributors: List<BackupContributor>,
        expectedGeneration: Long? = null,
    ): AppResult<Unit> =
        stateGate.withRestore(expectedGeneration) {
            deleteAbandonedStaging()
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
                if (!stateGate.state.value.recoveryRequired) rollbackFile.delete()
            }
        }

    /** Replays the retained pre-import archive; shell policy chooses when to invoke recovery. */
    suspend fun recoverInterruptedRestore(contributors: List<BackupContributor>): AppResult<Unit> =
        stateGate.withRestore {
            deleteAbandonedStaging()
            if (!stateGate.state.value.recoveryRequired) return@withRestore AppResult.Success(Unit)
            val archive = stateGate.recoveryArchive()
            if (archive == null || !archive.isFile) return@withRestore AppResult.Failure(AppError.Unexpected(
                BackupRecoveryRequiredException("Petu couldn't find its saved recovery archive. Recovery can't continue; editing and sharing stay paused."),
            ))
            val failure = rollback(archive, contributors)
            if (failure != null) recoveryFailure(null, failure) else {
                archive.delete()
                AppResult.Success(Unit)
            }
        }

    /** Call under the snapshot/restore lock, before this operation creates any staging. */
    private fun deleteAbandonedStaging() {
        for (file in context.cacheDir.listFiles().orEmpty()) {
            if (CACHE_STAGING_NAME.matches(file.name)) deleteTransientPath(file)
        }

        // A journaled archive may still be needed even when recovery cannot start.
        if (stateGate.state.value.recoveryRequired) return
        val journaledArchive = stateGate.recoveryArchive()
        for (file in stateGate.recoveryDirectory.listFiles().orEmpty()) {
            if (file != journaledArchive && file.isFile && BACKUP_RECOVERY_ARCHIVE_NAME.matches(file.name)) {
                deleteTransientPath(file)
            }
        }
    }

    private fun deleteTransientPath(file: File) {
        try {
            // Files.walk does not follow symlinks by default.
            Files.walk(file.toPath()).use { paths ->
                paths.sorted(Comparator.reverseOrder()).forEach { Files.deleteIfExists(it) }
            }
        } catch (failure: Exception) {
            PetuDiagnostics.failure("backup.staging", "cleanup_failed", failure)
        }
    }

    private suspend fun rollback(file: File, contributors: List<BackupContributor>): Throwable? =
        stateGate.withNonCancellableRestore {
            try {
                check(file.isFile) { "Restore recovery archive is unavailable." }
                val result = file.inputStream().use { importZip(it, contributors, continueOnFailure = true, isRollback = true) }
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
        val input = PushbackInputStream(source.bufferedForBackup(), ZIP_MAGIC.size)
        val prefix = input.readBackupPrefix(ZIP_MAGIC.size)
        if (prefix.isNotEmpty()) input.unread(prefix)
        return if (prefix.contentEquals(ZIP_MAGIC)) {
            importZip(input, contributors, state)
        } else {
            importLegacyV1(readLimited(input, MAX_LEGACY_JSON_BYTES), contributors, state)
        }
    }

    private suspend fun importZip(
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
            var extractedPayloadBytes = 0L
            val seenEntries = mutableSetOf<String>()
            val payloadEntries = mutableSetOf<String>()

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
                            require(name == "files" || name.startsWith("files/") || name == PAYLOAD_DIRECTORY) {
                                "Unexpected directory in backup: $name"
                            }
                        }
                        else -> {
                            val isPayload = name.startsWith("$PAYLOAD_DIRECTORY/")
                            require(name.startsWith("files/") || isPayload) { "Unexpected file in backup: $name" }
                            if (isPayload) {
                                require(PAYLOAD_PATH.matches(name)) { "Invalid backup payload path." }
                                payloadEntries += name
                            }
                            val outFile = safeChild(tempDir, name)
                            outFile.parentFile?.let { parent ->
                                require(parent.mkdirs() || parent.isDirectory) { "Could not create backup staging path." }
                            }
                            outFile.outputStream().use { out ->
                                val limit = if (isPayload) minOf(MAX_DOMAIN_PAYLOAD_BYTES,
                                    MAX_TOTAL_PAYLOAD_BYTES - extractedPayloadBytes) else MAX_SINGLE_FILE_BYTES
                                val copied = copyLimited(zip, out, minOf(limit, MAX_TOTAL_EXTRACTED_BYTES - extractedBytes))
                                extractedBytes += copied
                                if (isPayload) extractedPayloadBytes += copied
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
            validatePayloadFiles(envelope, tempDir, payloadEntries)
            if (continueOnFailure) require(contributors.all { it.domain in envelope.domains }) {
                "Restore recovery archive is missing a required domain."
            }

            // All archive-level validation happens before the first contributor is
            // allowed to replace live data. Contributors still own domain-specific
            // validation/migration, but malformed paths/versions cannot cause a
            // half-import anymore.
            val readContext = FileBackupReadContext(tempDir, isRollback)
            var restorationFailure: Exception? = null
            for (contributor in contributors.sortedByDescending { it.restoresProfileIdentity }) {
                val block = envelope.domains[contributor.domain] ?: continue
                val scopedContext = ScopedBackupReadContext(readContext, contributor.domain)
                currentCoroutineContext().ensureActive()
                state.startMutation()
                try {
                    val payload = block.dataFile?.let { readPayload(safeChild(tempDir, it)) } ?: block.data
                    contributor.import(payload, block.version, scopedContext)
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
        require(envelope.formatVersion in EMBEDDED_BACKUP_FORMAT_VERSION..BACKUP_FORMAT_VERSION) {
            "Unsupported backup format ${envelope.formatVersion}; expected $BACKUP_FORMAT_VERSION."
        }
        require(envelope.domains.size <= MAX_DOMAINS) { "Backup contains too many domains." }
        val byDomain = contributors.associateBy { it.domain }
        envelope.domains.forEach { (domain, block) ->
            requireValidDomain(domain)
            require(block.version >= 1) { "Invalid payload version for $domain." }
            if (block.dataFile != null) {
                require(envelope.formatVersion >= 3 && block.data == JsonNull) { "Ambiguous backup payload for $domain." }
                require(block.dataFile == payloadPath(domain)) { "Invalid backup payload path for $domain." }
                require(block.dataBytes != null && block.dataBytes in 1..MAX_DOMAIN_PAYLOAD_BYTES) { "Invalid backup payload size." }
                require(block.dataSha256 != null && SHA256.matches(block.dataSha256)) { "Invalid backup payload checksum." }
            } else {
                require(block.dataBytes == null && block.dataSha256 == null) { "Ambiguous backup payload for $domain." }
            }
            byDomain[domain]?.let { contributor ->
                require(block.version <= contributor.version) {
                    "Backup domain $domain is version ${block.version}, newer than this app supports (${contributor.version})."
                }
            }
        }
    }

    private suspend fun validatePayloadFiles(envelope: BackupEnvelope, root: File, entries: Set<String>) {
        val referenced = envelope.domains.values.mapNotNull { it.dataFile }.toSet()
        require(referenced == entries) { "Backup contains missing or unreferenced record data." }
        var total = 0L
        for (block in envelope.domains.values) {
            total += block.dataBytes ?: encodedPayloadSize(block.data)
            require(total <= MAX_TOTAL_PAYLOAD_BYTES) { "Backup record data exceeds the supported size." }
        }
        for (block in envelope.domains.values) {
            val name = block.dataFile ?: continue
            currentCoroutineContext().ensureActive()
            val file = safeChild(root, name)
            require(file.isFile && file.length() == block.dataBytes) { "Backup record data is incomplete." }
            val digest = MessageDigest.getInstance("SHA-256")
            file.inputStream().use { input ->
                val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
                while (true) {
                    currentCoroutineContext().ensureActive()
                    val count = input.read(buffer)
                    if (count < 0) break
                    digest.update(buffer, 0, count)
                }
            }
            require(digest.digest().hex() == block.dataSha256) { "Backup record data checksum does not match." }
            // Validate every JSON payload before any domain can mutate. Discard
            // this tree, then load just the domain being applied, to bound memory.
            validatePayloadJson(file)
        }
    }

    private fun readPayload(file: File): JsonElement = file.inputStream().use {
        json.decodeFromStream(JsonElement.serializer(), it)
    }

    private fun validatePayloadJson(file: File) { readPayload(file) }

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
        var imported = false
        for (importer in legacyImporters) {
            if (importer.tryImportLegacyV1(root, NoFilesBackupReadContext)) imported = true
        }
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

    private class PayloadOutputStream(destination: OutputStream) : java.io.FilterOutputStream(destination) {
        var bytesWritten = 0L
            private set
        override fun write(value: Int) {
            require(bytesWritten < MAX_DOMAIN_PAYLOAD_BYTES) { "Backup record data exceeds the supported size." }
            out.write(value)
            bytesWritten++
        }
        override fun write(bytes: ByteArray, offset: Int, length: Int) {
            require(length.toLong() <= MAX_DOMAIN_PAYLOAD_BYTES - bytesWritten) { "Backup record data exceeds the supported size." }
            out.write(bytes, offset, length)
            bytesWritten += length
        }
    }

    private class ZipBackupWriteContext(private val zip: ZipOutputStream) : BackupWriteContext {
        private var entries = 0
        private var totalBytes = 0L
        override suspend fun putFile(relativePath: String, source: File) {
            val safe = normalizeRelativePath(relativePath)
            putEntry("files/$safe", source)
        }
        suspend fun putPayload(path: String, source: File) {
            require(PAYLOAD_PATH.matches(path)) { "Invalid backup payload path." }
            putEntry(path, source)
        }
        private suspend fun putEntry(path: String, source: File) {
            currentCoroutineContext().ensureActive()
            require(++entries < MAX_ZIP_ENTRIES) { "Backup contains too many files." }
            zip.putNextEntry(ZipEntry(path))
            totalBytes += source.inputStream().use { copyLimited(it, zip, minOf(MAX_SINGLE_FILE_BYTES, MAX_TOTAL_EXTRACTED_BYTES - totalBytes)) }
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
        const val MAX_DOMAIN_PAYLOAD_BYTES = 64L * 1024 * 1024
        const val MAX_TOTAL_PAYLOAD_BYTES = 128L * 1024 * 1024
        const val MAX_INLINE_DOMAIN_BYTES = 256L * 1024
        const val MAX_INLINE_TOTAL_BYTES = 1024L * 1024
        const val PAYLOAD_DIRECTORY = "payloads"
        val CACHE_STAGING_NAME = Regex("backup_(export_[0-9a-f-]{36}|import_-?[0-9]{1,19})")
        val PAYLOAD_PATH = Regex("payloads/[a-z0-9][a-z0-9_-]{0,39}\\.json")
        val SHA256 = Regex("[a-f0-9]{64}")
        val ZIP_MAGIC = byteArrayOf('P'.code.toByte(), 'K'.code.toByte(), 3, 4)

        fun payloadPath(domain: String) = "$PAYLOAD_DIRECTORY/$domain.json"
        fun ByteArray.hex(): String = joinToString("") { "%02x".format(Locale.ROOT, it) }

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
