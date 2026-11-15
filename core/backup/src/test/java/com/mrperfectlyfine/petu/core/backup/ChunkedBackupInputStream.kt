package com.mrperfectlyfine.petu.core.backup

import java.io.ByteArrayInputStream
import java.io.InputStream

/** Models a pipe/provider that cannot report availability and returns short chunks. */
internal class ChunkedBackupInputStream(
    bytes: ByteArray,
    private val zeroBeforeChunk: Boolean = false,
) : InputStream() {
    private val source = ByteArrayInputStream(bytes)
    private var returnZero = zeroBeforeChunk
    override fun read(): Int = source.read()
    override fun read(bytes: ByteArray, offset: Int, length: Int): Int {
        if (length == 0) return 0
        if (returnZero) { returnZero = false; return 0 }
        returnZero = zeroBeforeChunk
        return source.read(bytes, offset, minOf(length, 2))
    }
    override fun available(): Int = 0
}
