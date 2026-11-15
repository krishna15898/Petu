package com.mrperfectlyfine.petu.core.ai.provider.local

import io.ktor.utils.io.ByteReadChannel
import io.ktor.utils.io.readAvailable
import java.io.File
import java.io.FileOutputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Copies a Ktor response channel directly to disk without adapting it to a blocking
 * InputStream. The old ByteReadChannel.toInputStream() bridge enters coroutine
 * event-loop internals and is much more sensitive to coroutine-runtime ABI skew.
 */
internal suspend fun copyDownloadChannelToFile(
    channel: ByteReadChannel,
    target: File,
    append: Boolean,
): Long = withContext(Dispatchers.IO) {
    FileOutputStream(target, append).use { output ->
        val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
        var total = 0L

        while (true) {
            val read = channel.readAvailable(buffer, 0, buffer.size)
            if (read == -1) break
            if (read == 0) continue

            output.write(buffer, 0, read)
            total += read
        }

        total
    }
}


/** Returns the first byte advertised by an RFC 7233 Content-Range header. */
internal fun contentRangeStart(value: String?): Long? {
    if (value.isNullOrBlank()) return null
    val match = Regex("""bytes\s+(\d+)-\d+/(?:\d+|\*)""", RegexOption.IGNORE_CASE)
        .matchEntire(value.trim())
        ?: return null
    return match.groupValues[1].toLongOrNull()
}
