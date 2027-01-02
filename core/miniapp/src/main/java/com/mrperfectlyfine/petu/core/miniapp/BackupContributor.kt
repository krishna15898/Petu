package com.mrperfectlyfine.petu.core.miniapp

import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import java.io.File

/**
 * A mini-app's participation in the unified backup/export/import engine
 * (`:core:backup`). Lives here, not in `:core:backup`, so [MiniApp] can reference
 * it without `:core:miniapp` taking on a `:core:*` dependency (see rule 4 in
 * docs/super-app/00-overview.md) - `:core:backup` depends on `:core:miniapp` to
 * consume this contract, not the other way around.
 */
interface BackupContributor {
    /** Must equal the mini-app id; becomes the domain key in the envelope. */
    val domain: String

    /** Version of THIS domain's payload schema. */
    val version: Int

    /** Restore the shared profile before any module reconciles device-local permissions. */
    val restoresProfileIdentity: Boolean get() = false

    suspend fun export(ctx: BackupWriteContext): JsonElement
    suspend fun import(payload: JsonElement, payloadVersion: Int, ctx: BackupReadContext)
}

/** Lets a contributor add binary files (meal images, receipts) to the archive. */
interface BackupWriteContext {
    suspend fun putFile(relativePath: String, source: File)
}

/** Lets a contributor read back binary files it wrote during export. */
interface BackupReadContext {
    /** Internal recovery must restore the exact pre-import state, not merge live consent. */
    val isRollback: Boolean get() = false
    suspend fun getFile(relativePath: String): File?
}

/**
 * Optional extra a [BackupContributor] implements to recognize and migrate its
 * slice of a legacy, pre-v2 backup file (a bare JSON object, no `formatVersion`
 * envelope). The engine hands the raw root object to every contributor that
 * implements this; each one decides for itself whether the shape belongs to it and
 * returns true if it imported something.
 */
interface LegacyV1BackupImporter {
    suspend fun tryImportLegacyV1(root: JsonObject, ctx: BackupReadContext): Boolean
}
