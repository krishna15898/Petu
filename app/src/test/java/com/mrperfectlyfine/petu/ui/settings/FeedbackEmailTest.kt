package com.mrperfectlyfine.petu.ui.settings

import android.content.Intent
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29], manifest = Config.NONE, application = android.app.Application::class)
class FeedbackEmailTest {
    @Test fun feedbackOpensAnAddressedEmailDraftWithoutAttachingPrivateRecords() {
        val intent = feedbackEmailIntent(FEEDBACK_EMAIL, "test-version")
        assertEquals(Intent.ACTION_SENDTO, intent.action)
        assertEquals("mailto", intent.data?.scheme)
        assertEquals("feedback.petu@gmail.com", intent.data?.schemeSpecificPart)
        assertEquals("Petu feedback", intent.getStringExtra(Intent.EXTRA_SUBJECT))
        assertEquals("Petu version: test-version\n\n", intent.getStringExtra(Intent.EXTRA_TEXT))
        assertFalse(intent.hasExtra(Intent.EXTRA_STREAM))
    }
}
