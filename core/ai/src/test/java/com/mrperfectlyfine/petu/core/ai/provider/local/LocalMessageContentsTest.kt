package com.mrperfectlyfine.petu.core.ai.provider.local

import com.mrperfectlyfine.petu.core.ai.provider.LlmPart
import org.junit.Assert.*
import org.junit.Test

class LocalMessageContentsTest {
    @Test fun visionInputPreservesJpegBytesAndTextImageOrdering() {
        val jpeg = byteArrayOf(0xff.toByte(), 0xd8.toByte(), 1, 2, 0xff.toByte(), 0xd9.toByte())
        val result = localMessageParts<Any>(listOf(
            LlmPart.Text("Analyze this meal"), LlmPart.Image(jpeg), LlmPart.Text("Include portion sizes"),
        ), supportsVision = true, text = { it }, image = { it })
        assertEquals(3, result.size)
        assertEquals("Analyze this meal", result[0])
        assertArrayEquals(jpeg, result[1] as ByteArray)
        assertEquals("Include portion sizes", result[2])
        // Actual NutritionLocalAnalysisWorker photo payload: instructions are in system.
        val photoOnly = localMessageParts<Any>(listOf(LlmPart.Image(jpeg)), true, { it }, { it })
        assertArrayEquals(jpeg, photoOnly.single() as ByteArray)
    }

    @Test fun textOnlyInputWorksButRejectsPhotosRatherThanDiscardingThem() {
        val text = LlmPart.Text("Two rotis")
        assertEquals("Two rotis", localMessageParts<Any>(listOf(text), false, { it }, { it }).single())
        assertThrows(IllegalArgumentException::class.java) {
            localMessageParts<Any>(listOf(text, LlmPart.Image(byteArrayOf(1))), false, { it }, { it })
        }
        assertThrows(IllegalArgumentException::class.java) {
            localMessageParts<Any>(listOf(LlmPart.Image(byteArrayOf(1))), false, { it }, { it })
        }
    }
}
