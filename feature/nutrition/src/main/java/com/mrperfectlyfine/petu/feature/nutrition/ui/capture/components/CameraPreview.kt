package com.mrperfectlyfine.petu.feature.nutrition.ui.capture.components

import androidx.camera.core.Preview
import androidx.camera.view.PreviewView
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView

/**
 * A simplified, stateless composable that displays the camera feed.
 * It takes a Preview use case and sets its surface provider.
 */
@Composable
fun CameraPreview(
    modifier: Modifier = Modifier,
    preview: Preview
) {
    AndroidView(
        factory = { context ->
            PreviewView(context).apply {
                scaleType = PreviewView.ScaleType.FIT_CENTER
                preview.setSurfaceProvider(surfaceProvider)
            }
        },
        modifier = modifier
    )
}