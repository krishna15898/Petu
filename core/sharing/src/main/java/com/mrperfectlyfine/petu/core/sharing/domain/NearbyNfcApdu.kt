package com.mrperfectlyfine.petu.core.sharing.domain

import java.io.ByteArrayOutputStream

// Use short ISO 7816 commands and replies on Android devices without extended APDU support.
internal object NearbyNfcApdu {
    const val CHUNK = 240
    const val APPEND = 0x10
    const val COMMIT = 0x11
    const val READ = 0x12
    val OK = byteArrayOf(0x90.toByte(), 0)
    val MORE = byteArrayOf(0x61, 0)
    val ERROR = byteArrayOf(0x69, 0x85.toByte())

    fun select(aid: String): ByteArray {
        val bytes = aid.chunked(2).map { it.toInt(16).toByte() }.toByteArray()
        return byteArrayOf(0, 0xa4.toByte(), 4, 0, bytes.size.toByte()) + bytes
    }

    fun command(instruction: Int, data: ByteArray = byteArrayOf()): ByteArray =
        byteArrayOf(0x80.toByte(), instruction.toByte(), 0, 0, data.size.toByte()) + data

    fun exchange(frame: ByteArray, transceive: (ByteArray) -> ByteArray): ByteArray {
        require(frame.size in 1..MAX_FRAME_BYTES)
        var offset = 0
        while (offset < frame.size) {
            val next = minOf(offset + CHUNK, frame.size)
            check(transceive(command(APPEND, frame.copyOfRange(offset, next))).contentEquals(OK))
            offset = next
        }
        check(transceive(command(COMMIT)).contentEquals(OK))
        val reply = ByteArrayOutputStream()
        do {
            val chunk = transceive(command(READ))
            require(chunk.size in 3..(CHUNK + 2))
            val status = chunk.copyOfRange(chunk.size - 2, chunk.size)
            val final = status.contentEquals(OK)
            require(final || (status.contentEquals(MORE) && chunk.size == CHUNK + 2))
            require(reply.size() + chunk.size - 2 <= MAX_FRAME_BYTES)
            reply.write(chunk, 0, chunk.size - 2)
            if (final) return reply.toByteArray()
        } while (true)
    }
}

/** Single selected contact. The service calls this from the main thread. */
internal class NearbyNfcMailbox(private val select: ByteArray) {
    private val request = ByteArrayOutputStream()
    private var reply: ByteArray? = null
    private var cursor = 0
    private var selected = false
    private var processing = false

    /** A complete request is handed to the caller for asynchronous domain processing. */
    fun accept(command: ByteArray): Result {
        if (!selected && command.contentEquals(select)) {
            selected = true
            return Result.Response(NearbyNfcApdu.OK)
        }
        if (!selected || processing || command.size !in 5..(NearbyNfcApdu.CHUNK + 5) ||
            command[0] != 0x80.toByte() || command[2] != 0.toByte() || command[3] != 0.toByte() ||
            (command[4].toInt() and 0xff) != command.size - 5
        ) return reject()

        return when (command[1].toInt()) {
            NearbyNfcApdu.APPEND -> {
                if (reply != null || command.size == 5 || request.size() + command.size - 5 > MAX_FRAME_BYTES) {
                    return reject()
                }
                request.write(command, 5, command.size - 5)
                Result.Response(NearbyNfcApdu.OK)
            }
            NearbyNfcApdu.COMMIT -> {
                if (reply != null || command.size != 5 || request.size() == 0) return reject()
                processing = true
                Result.Request(request.toByteArray().also { request.reset() })
            }
            NearbyNfcApdu.READ -> {
                val data = reply ?: return reject()
                if (command.size != 5) return reject()
                val end = minOf(cursor + NearbyNfcApdu.CHUNK, data.size)
                val chunk = data.copyOfRange(cursor, end)
                cursor = end
                val finished = end == data.size
                if (finished) {
                    reply = null
                    cursor = 0
                }
                Result.Response(chunk + if (finished) NearbyNfcApdu.OK else NearbyNfcApdu.MORE)
            }
            else -> reject()
        }
    }

    fun complete(frame: ByteArray): ByteArray {
        if (!processing || frame.size !in 1..MAX_FRAME_BYTES) return reject().bytes
        processing = false
        reply = frame
        return NearbyNfcApdu.OK
    }

    private fun reject(): Result.Response {
        selected = false
        processing = false
        request.reset()
        reply = null
        cursor = 0
        return Result.Response(NearbyNfcApdu.ERROR)
    }

    sealed interface Result {
        data class Response(val bytes: ByteArray) : Result
        data class Request(val bytes: ByteArray) : Result
    }
}
