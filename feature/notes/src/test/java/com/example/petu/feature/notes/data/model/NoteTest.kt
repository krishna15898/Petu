package com.example.petu.feature.notes.data.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.Instant

class NoteTest {

    private fun note(title: String = "", body: String = ""): Note =
        Note(title = title, body = body, createdAt = Instant.EPOCH, updatedAt = Instant.EPOCH)

    @Test
    fun `firstBodyLine returns the first non-blank line`() {
        val result = note(body = "\n  \nfirst real line\nsecond line").firstBodyLine()

        assertEquals("first real line", result)
    }

    @Test
    fun `firstBodyLine trims surrounding whitespace`() {
        assertEquals("hello", note(body = "   hello   ").firstBodyLine())
    }

    @Test
    fun `firstBodyLine is null when the body is blank or empty`() {
        assertNull(note(body = "").firstBodyLine())
        assertNull(note(body = "\n\n   \n").firstBodyLine())
    }

    @Test
    fun `displayTitle prefers a non-blank title over the body`() {
        assertEquals("My Title", note(title = "My Title", body = "some body text").displayTitle())
    }

    @Test
    fun `displayTitle falls back to firstBodyLine when title is blank`() {
        assertEquals("body line one", note(title = "  ", body = "body line one\nmore").displayTitle())
    }

    @Test
    fun `displayTitle falls back to Untitled when both title and body are blank`() {
        assertEquals("Untitled", note(title = "", body = "").displayTitle())
    }
}
