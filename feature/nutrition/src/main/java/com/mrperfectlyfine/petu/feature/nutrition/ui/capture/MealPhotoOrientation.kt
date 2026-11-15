package com.mrperfectlyfine.petu.feature.nutrition.ui.capture

import android.view.OrientationEventListener
import android.view.Surface

/** CameraX target rotation follows the physical camera, including with screen rotation locked. */
internal fun mealPhotoRotation(orientation: Int): Int? = when (orientation) {
    OrientationEventListener.ORIENTATION_UNKNOWN -> null
    in 45 until 135 -> Surface.ROTATION_270
    in 135 until 225 -> Surface.ROTATION_180
    in 225 until 315 -> Surface.ROTATION_90
    in 0 until 45, in 315 until 360 -> Surface.ROTATION_0
    else -> null
}
