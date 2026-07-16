package com.example.petu.feature.nutrition.ui.capture

import android.Manifest
import android.content.Context
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.AspectRatio
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Bookmark
import androidx.compose.material.icons.outlined.FlashlightOff
import androidx.compose.material.icons.outlined.FlashlightOn
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material.icons.outlined.TextFields
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.petu.core.designsystem.components.PetuPillButton
import com.example.petu.core.designsystem.components.PetuTopBar
import com.example.petu.core.designsystem.theme.PetuInkMuted
import com.example.petu.feature.nutrition.ui.capture.components.CameraPreview
import com.google.accompanist.permissions.ExperimentalPermissionsApi
import com.google.accompanist.permissions.isGranted
import com.google.accompanist.permissions.rememberPermissionState
import java.io.File
import kotlin.coroutines.resume
import kotlin.coroutines.suspendCoroutine

@OptIn(ExperimentalPermissionsApi::class)
@Composable
fun CaptureScreen(
    onImageAvailable: (Uri) -> Unit,
    onNavigateBack: () -> Unit,
    onNavigateToTextInput: () -> Unit,
    onNavigateToSavedMeals: () -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = androidx.lifecycle.compose.LocalLifecycleOwner.current
    val cameraPermissionState = rememberPermissionState(permission = Manifest.permission.CAMERA)

    // Remember the CameraX UseCase instances
    val imageCapture = remember {
        ImageCapture.Builder()
            .setTargetAspectRatio(AspectRatio.RATIO_16_9)
            .build()
    }
    val preview = remember {
        Preview.Builder()
            .setTargetAspectRatio(AspectRatio.RATIO_16_9)
            .build()
    }

    // --- MODIFICATION START: State management for flashlight ---
    var camera by remember { mutableStateOf<Camera?>(null) }
    var torchEnabled by remember { mutableStateOf(false) }

    // This effect handles binding the camera use cases to the lifecycle
    LaunchedEffect(cameraPermissionState.status) {
        if (cameraPermissionState.status.isGranted) {
            val cameraProvider = context.getCameraProvider()
            cameraProvider.unbindAll()
            camera = cameraProvider.bindToLifecycle(
                lifecycleOwner,
                CameraSelector.DEFAULT_BACK_CAMERA,
                preview,
                imageCapture
            )
            // Set initial torch state based on the camera
            torchEnabled = camera?.cameraInfo?.torchState?.value == androidx.camera.core.TorchState.ON
        }
    }
    // --- MODIFICATION END ---

    val galleryLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        uri?.let(onImageAvailable)
    }

    Scaffold(containerColor = MaterialTheme.colorScheme.background) { padding ->
        Column(modifier = Modifier.padding(padding).fillMaxSize()) {
            PetuTopBar(
                title = "Take a Picture",
                onNavigateBack = onNavigateBack,
                modifier = Modifier.padding(horizontal = 14.dp),
                actions = {
                    // Only show the button if the camera has a flash unit
                    if (camera?.cameraInfo?.hasFlashUnit() == true) {
                        IconButton(onClick = {
                            // Toggle the torch state
                            torchEnabled = !torchEnabled
                            camera?.cameraControl?.enableTorch(torchEnabled)
                        }) {
                            Icon(
                                imageVector = if (torchEnabled) Icons.Outlined.FlashlightOn else Icons.Outlined.FlashlightOff,
                                contentDescription = if (torchEnabled) "Turn Flashlight Off" else "Turn Flashlight On",
                                tint = PetuInkMuted,
                            )
                        }
                    }
                },
            )
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            if (cameraPermissionState.status.isGranted) {
                // Pass the Preview use case to our simplified component
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(16f / 9f)
                ) {
                    CameraPreview(preview = preview, modifier = Modifier.fillMaxSize())
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(Alignment.BottomCenter)
                        .padding(bottom = 120.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    ShutterButton(onClick = { takePhoto(context, imageCapture, onImageAvailable) })
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(Alignment.BottomCenter)
                        .padding(bottom = 36.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = { galleryLauncher.launch("image/*") },
                        modifier = Modifier
                            .size(64.dp)
                            .background(Color.Black.copy(alpha = 0.5f), CircleShape)
                    ) {
                        Icon(
                            Icons.Outlined.PhotoLibrary,
                            "Select from Gallery",
                            modifier = Modifier.size(32.dp),
                            tint = Color.White
                        )
                    }
                    IconButton(
                        onClick = onNavigateToSavedMeals,
                        modifier = Modifier
                            .size(64.dp)
                            .background(Color.Black.copy(alpha = 0.5f), CircleShape)
                    ) {
                        Icon(
                            Icons.Outlined.Bookmark,
                            "Select from Saved Meals",
                            modifier = Modifier.size(32.dp),
                            tint = Color.White
                        )
                    }
                    IconButton(
                        onClick = onNavigateToTextInput,
                        modifier = Modifier
                            .size(64.dp)
                            .background(Color.Black.copy(alpha = 0.5f), CircleShape)
                    ) {
                        Icon(
                            Icons.Outlined.TextFields,
                            "Describe with Text",
                            modifier = Modifier.size(32.dp),
                            tint = Color.White
                        )
                    }
                }
            } else {
                Column(
                    modifier = Modifier.fillMaxSize().padding(horizontal = 32.dp),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        "Camera permission is required to use this feature.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = PetuInkMuted,
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                    )
                    Spacer(modifier = Modifier.height(16.dp))
                    PetuPillButton(
                        text = "Grant Permission",
                        onClick = { cameraPermissionState.launchPermissionRequest() },
                    )
                }
            }
        }
        }
    }
}

// Coroutine-friendly way to get the CameraProvider
private suspend fun Context.getCameraProvider(): ProcessCameraProvider =
    suspendCoroutine { continuation ->
        ProcessCameraProvider.getInstance(this).also { future ->
            future.addListener({
                continuation.resume(future.get())
            }, ContextCompat.getMainExecutor(this))
        }
    }

@Composable
private fun ShutterButton(onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .size(80.dp)
            .clip(CircleShape)
            .clickable(onClick = onClick)
            .border(4.dp, Color.White, CircleShape),
        contentAlignment = Alignment.Center
    ) {
        Box(modifier = Modifier
            .size(64.dp)
            .clip(CircleShape)
            .background(Color.White))
    }
}

private fun takePhoto(
    context: Context,
    imageCapture: ImageCapture,
    onImageAvailable: (Uri) -> Unit
) {
    val photoFile = File(context.cacheDir, "petu_${System.currentTimeMillis()}.jpg")
    val outputOptions = ImageCapture.OutputFileOptions.Builder(photoFile).build()
    imageCapture.takePicture(
        outputOptions,
        context.mainExecutor,
        object : ImageCapture.OnImageSavedCallback {
            override fun onImageSaved(output: ImageCapture.OutputFileResults) {
                val savedUri = Uri.fromFile(photoFile)
                onImageAvailable(savedUri)
            }
            override fun onError(exc: ImageCaptureException) {
                println("Photo capture failed: ${exc.message}")
            }
        }
    )
}
