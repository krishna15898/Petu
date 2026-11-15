package com.mrperfectlyfine.petu.core.ai.provider.local

internal const val DOWNLOAD_FREE_SPACE_HEADROOM_BYTES: Long = 64L * 1024 * 1024

internal fun expectedModelBytes(sizeMb: Int?): Long? =
    sizeMb?.takeIf { it > 0 }?.toLong()?.times(1_000_000L)

internal fun remainingDownloadBytes(sizeMb: Int?, existingBytes: Long): Long? =
    expectedModelBytes(sizeMb)?.let { expected -> (expected - existingBytes.coerceAtLeast(0L)).coerceAtLeast(0L) }

internal fun hasEnoughDownloadSpace(usableBytes: Long, remainingBytes: Long?): Boolean {
    if (usableBytes <= 0 || remainingBytes == null) return true
    return usableBytes >= remainingBytes + DOWNLOAD_FREE_SPACE_HEADROOM_BYTES
}
