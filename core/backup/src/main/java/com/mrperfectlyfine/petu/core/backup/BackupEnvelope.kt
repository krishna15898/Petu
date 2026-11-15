package com.mrperfectlyfine.petu.core.backup

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonElement

const val BACKUP_FORMAT_VERSION = 3
internal const val EMBEDDED_BACKUP_FORMAT_VERSION = 2

/** `backup.json` at the root of the archive. See docs/super-app/02-data-and-backup.md. */
@Serializable
data class BackupEnvelope(
    val formatVersion: Int,
    val exportDate: String,
    val appVersionCode: Int,
    val domains: Map<String, DomainBlock>,
)

/** One mini-app's (or the shell's) contribution, keyed by [com.mrperfectlyfine.petu.core.miniapp.BackupContributor.domain]. */
@Serializable
data class DomainBlock(
    val version: Int,
    val data: JsonElement,
    /** Format 3 only: a bounded JSON file owned by this domain, instead of inline data. */
    val dataFile: String? = null,
    val dataBytes: Long? = null,
    val dataSha256: String? = null,
)
