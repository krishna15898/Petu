package com.mrperfectlyfine.petu.core.backup

import java.io.BufferedInputStream
import java.io.FilterInputStream
import java.io.InputStream

/** Normalize a non-progressing provider before buffering can mistake it for EOF. */
internal fun InputStream.bufferedForBackup(): BufferedInputStream =
    BufferedInputStream(object : FilterInputStream(this) {
        override fun read(bytes: ByteArray, offset: Int, length: Int): Int {
            val count = super.read(bytes, offset, length)
            if (count != 0 || length == 0) return count
            val single = super.read()
            if (single < 0) return -1
            bytes[offset] = single.toByte()
            return 1
        }
    })

/** A format probe must tolerate short reads without consuming a plain input's prefix. */
internal fun InputStream.readBackupPrefix(size: Int): ByteArray {
    val prefix = ByteArray(size)
    var count = 0
    while (count < size) {
        val read = read(prefix, count, size - count)
        if (read < 0) break
        if (read == 0) {
            val single = read()
            if (single < 0) break
            prefix[count++] = single.toByte()
        } else count += read
    }
    return prefix.copyOf(count)
}
