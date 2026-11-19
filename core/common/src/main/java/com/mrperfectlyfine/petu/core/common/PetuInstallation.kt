package com.mrperfectlyfine.petu.core.common

import android.content.Context

/** Names that escape Android's per-app sandbox when both editions are installed. */
enum class PetuInstallation(
    val linkScheme: String,
    val backupFileStem: String,
    val nearbyServiceType: String,
) {
    STANDARD("petu", "petu_auto_backup", "_petu-split3._tcp."),
    PREVIEW("petu-preview", "petu_preview_auto_backup", "_petu-preview3._tcp."),
}

val Context.petuInstallation: PetuInstallation
    get() = if (packageName == "com.mrperfectlyfine.petu.preview") PetuInstallation.PREVIEW else PetuInstallation.STANDARD
