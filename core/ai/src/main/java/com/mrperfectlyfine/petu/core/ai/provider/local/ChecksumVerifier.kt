package com.mrperfectlyfine.petu.core.ai.provider.local

import java.io.File
import java.security.MessageDigest

/** Pure/JVM-testable so the download worker's verification logic doesn't need Robolectric. */
object ChecksumVerifier {

    fun sha256Hex(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { input ->
            val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
            var bytesRead: Int
            while (input.read(buffer).also { bytesRead = it } != -1) {
                digest.update(buffer, 0, bytesRead)
            }
        }
        return digest.digest().joinToString(separator = "") { "%02x".format(it) }
    }
}
