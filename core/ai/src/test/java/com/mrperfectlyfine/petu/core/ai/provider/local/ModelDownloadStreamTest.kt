package com.mrperfectlyfine.petu.core.ai.provider.local

import io.ktor.utils.io.ByteReadChannel
import java.nio.file.Files
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Test

class ModelDownloadStreamTest {

    @Test
    fun `copy writes response bytes directly to file`() = runBlocking {
        val file = Files.createTempFile("petu-model", ".part").toFile()
        try {
            val payload = ByteArray(32_768) { (it % 251).toByte() }
            val copied = copyDownloadChannelToFile(ByteReadChannel(payload), file, append = false)

            assertEquals(payload.size.toLong(), copied)
            assertArrayEquals(payload, file.readBytes())
        } finally {
            file.delete()
        }
    }

    @Test
    fun `copy appends when resuming a partial download`() = runBlocking {
        val file = Files.createTempFile("petu-model-resume", ".part").toFile()
        try {
            file.writeBytes(byteArrayOf(1, 2, 3))
            val copied = copyDownloadChannelToFile(
                ByteReadChannel(byteArrayOf(4, 5, 6)),
                file,
                append = true,
            )

            assertEquals(3L, copied)
            assertArrayEquals(byteArrayOf(1, 2, 3, 4, 5, 6), file.readBytes())
        } finally {
            file.delete()
        }
    }

    @Test
    fun `content range start is parsed only from valid byte ranges`() {
        assertEquals(123L, contentRangeStart("bytes 123-999/1000"))
        assertEquals(0L, contentRangeStart("bytes 0-9/*"))
        assertEquals(null, contentRangeStart("bytes */1000"))
        assertEquals(null, contentRangeStart("garbage"))
        assertEquals(null, contentRangeStart(null))
    }
}
