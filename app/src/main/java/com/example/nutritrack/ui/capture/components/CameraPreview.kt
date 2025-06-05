package com.example.nutritrack.ui.capture.components

import android.content.Context
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageCapture
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import kotlin.coroutines.resume
import kotlin.coroutines.suspendCoroutine

@Composable
fun CameraPreview(
    modifier: Modifier = Modifier,
    imageCapture: ImageCapture // It's good practice to pass this in
) {
    val context = LocalContext.current
    val lifecycleOwner = androidx.lifecycle.compose.LocalLifecycleOwner.current

    // 1. Remember the Preview use case at the top level of the composable
    val previewUseCase = remember {
        Preview.Builder().build()
    }

    // 2. Use AndroidView to display the camera feed.
    // The `factory` block creates the View, and the `update` block is where you
    // connect the use case to the view's surface provider.
    AndroidView(
        factory = {
            val previewView = PreviewView(it)
            previewUseCase.setSurfaceProvider(previewView.surfaceProvider)
            previewView
        },
        modifier = modifier.fillMaxSize()
    )

    // 3. Use LaunchedEffect to handle the side effect of binding the camera
    LaunchedEffect(Unit) {
        try {
            // Await for the camera provider to be available
            val cameraProvider = context.getCameraProvider()

            // Unbind all previous use cases from the lifecycle
            cameraProvider.unbindAll()

            // Bind the desired use cases to the camera's lifecycle
            cameraProvider.bindToLifecycle(
                lifecycleOwner,
                CameraSelector.DEFAULT_BACK_CAMERA,
                previewUseCase, // Use the remembered preview use case
                imageCapture    // Use the imageCapture instance passed into the function
            )
        } catch (e: Exception) {
            // Log the error if binding fails
            e.printStackTrace()
        }
    }
}

// 4. (Recommended) A clean extension function to get the CameraProvider with coroutines
private suspend fun Context.getCameraProvider(): ProcessCameraProvider =
    suspendCoroutine { continuation ->
        ProcessCameraProvider.getInstance(this).also { future ->
            future.addListener({
                continuation.resume(future.get())
            }, ContextCompat.getMainExecutor(this))
        }
    }