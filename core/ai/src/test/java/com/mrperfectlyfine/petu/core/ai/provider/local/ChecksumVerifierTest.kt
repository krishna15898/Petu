package com.mrperfectlyfine.petu.core.ai.provider.local

import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class ChecksumVerifierTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun `sha256Hex matches a known answer for empty input`() {
        val file = tempFolder.newFile()

        // echo -n "" | sha256sum
        assertEquals(
            "e3b0c44298fc1c149afbf4c8996fb92427ae41e4649b934ca495991b7852b855",
            ChecksumVerifier.sha256Hex(file),
        )
    }

    @Test
    fun `sha256Hex matches a known answer for ASCII text`() {
        val file = tempFolder.newFile()
        file.writeText("abc")

        // echo -n "abc" | sha256sum
        assertEquals(
            "ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad",
            ChecksumVerifier.sha256Hex(file),
        )
    }

    @Test
    fun `sha256Hex differs for different content`() {
        val fileA = tempFolder.newFile("a.bin")
        val fileB = tempFolder.newFile("b.bin")
        fileA.writeText("content-a")
        fileB.writeText("content-b")

        assert(ChecksumVerifier.sha256Hex(fileA) != ChecksumVerifier.sha256Hex(fileB))
    }

    @Test
    fun `sha256Hex is stable across multiple reads`() {
        val file = tempFolder.newFile()
        file.writeBytes(ByteArray(20_000) { (it % 256).toByte() })

        assertEquals(ChecksumVerifier.sha256Hex(file), ChecksumVerifier.sha256Hex(file))
    }
}
