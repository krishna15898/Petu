package com.mrperfectlyfine.petu.feature.nutrition.ui.capture

import android.view.Surface
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class MealPhotoOrientationTest {
    @Test fun physicalLandscapeRotatesCaptureIndependentlyOfTheDisplay() {
        assertEquals(Surface.ROTATION_0, mealPhotoRotation(0))
        assertEquals(Surface.ROTATION_270, mealPhotoRotation(90))
        assertEquals(Surface.ROTATION_180, mealPhotoRotation(180))
        assertEquals(Surface.ROTATION_90, mealPhotoRotation(270))
    }
    @Test fun quadrantBoundariesAndUnknownOrientationDoNotInventAPortraitShot() {
        assertEquals(Surface.ROTATION_0, mealPhotoRotation(44))
        assertEquals(Surface.ROTATION_270, mealPhotoRotation(45))
        assertEquals(Surface.ROTATION_270, mealPhotoRotation(134))
        assertEquals(Surface.ROTATION_180, mealPhotoRotation(135))
        assertEquals(Surface.ROTATION_180, mealPhotoRotation(224))
        assertEquals(Surface.ROTATION_90, mealPhotoRotation(225))
        assertEquals(Surface.ROTATION_90, mealPhotoRotation(314))
        assertEquals(Surface.ROTATION_0, mealPhotoRotation(315))
        assertEquals(Surface.ROTATION_0, mealPhotoRotation(359))
        assertNull(mealPhotoRotation(-1))
        assertNull(mealPhotoRotation(360))
    }
}
