package com.example.petu.core.backup

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonElement

const val BACKUP_FORMAT_VERSION = 2

/** `backup.json` at the root of the archive. See docs/super-app/02-data-and-backup.md. */
@Serializable
data class BackupEnvelope(
    val formatVersion: Int,
    val exportDate: String,
    val appVersionCode: Int,
    val domains: Map<String, DomainBlock>,
)

/** One mini-app's (or the shell's) contribution, keyed by [com.example.petu.core.miniapp.BackupContributor.domain]. */
@Serializable
data class DomainBlock(
    val version: Int,
    val data: JsonElement,
)
