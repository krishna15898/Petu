package com.mrperfectlyfine.petu

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.mrperfectlyfine.petu.core.designsystem.components.PetuPillButton
import com.mrperfectlyfine.petu.core.designsystem.theme.PetuTheme
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Tiny instrumentation/Compose contract smoke test. Local preflight compiles this
 * source set; run it on an emulator/device when doing UI acceptance.
 */
@RunWith(AndroidJUnit4::class)
class PetuUiSmokeTest {
    @get:Rule
    val compose = createComposeRule()

    @Test
    fun sharedPrimaryButtonIsReachableAndClickable() {
        var clicked = false

        compose.setContent {
            PetuTheme {
                PetuPillButton(
                    text = "Save",
                    onClick = { clicked = true },
                )
            }
        }

        compose.onNodeWithText("Save")
            .assertIsDisplayed()
            .performClick()

        assertTrue(clicked)
    }
}
