package com.example.petu.ui.capture

import android.Manifest
import android.content.Context
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AddCircle
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.example.petu.ui.capture.components.CameraPreview
import com.google.accompanist.permissions.ExperimentalPermissionsApi
import com.google.accompanist.permissions.isGranted
import com.google.accompanist.permissions.rememberPermissionState
import java.io.File

@OptIn(ExperimentalPermissionsApi::class, ExperimentalMaterial3Api::class)
@Composable
fun CaptureScreen(
    // Renamed callback to handle images from both sources
    onImageAvailable: (Uri) -> Unit,
    onNavigateBack: () -> Unit
) {
    val context = LocalContext.current
    val cameraPermissionState = rememberPermissionState(permission = Manifest.permission.CAMERA)
    val imageCapture = remember { ImageCapture.Builder().build() }

    // This launcher handles the result from the Photo Picker
    val galleryLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        // When an image is selected, its URI is passed to the navigation callback
        uri?.let(onImageAvailable)
    }

    Scaffold(
        topBar = { TopAppBar(
            title = { Text("Select or Take a Picture") }, // Updated title
            navigationIcon = {
                IconButton(onClick = onNavigateBack) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, "Go back")
                }
            }
        ) },
    ) { padding ->
        Box(modifier = Modifier.padding(padding)) {
            if (cameraPermissionState.status.isGranted) {
                // --- Camera UI when permission is granted ---
                CameraPreview(imageCapture = imageCapture)

                // Updated layout to include both gallery and camera buttons
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(Alignment.BottomCenter)
                        .padding(bottom = 48.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    // Gallery Button
                    Button(
                        onClick = { galleryLauncher.launch("image/*") },
                        modifier = Modifier.height(72.dp)
                    ) {
                        Icon(Icons.Default.AddCircle, contentDescription = "Upload Picture", modifier = Modifier.size(36.dp))
                        Text("Upload", modifier = Modifier.padding(start = 8.dp), style = MaterialTheme.typography.titleMedium)
                    }

                    Spacer(modifier = Modifier.width(40.dp))

                    // Capture Button
                    Button(
                        onClick = {
                            takePhoto(context, imageCapture, onImageAvailable)
                        },
                        modifier = Modifier.height(72.dp)
                    ) {
                        Icon(Icons.Default.CheckCircle, contentDescription = "Take Picture", modifier = Modifier.size(36.dp))
                        Text("Capture", modifier = Modifier.padding(start = 8.dp), style = MaterialTheme.typography.titleMedium)
                    }
                }
            } else {
                // --- Permission request UI (unchanged) ---
                Column(
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text("Camera permission is required to use this feature.")
                    Spacer(modifier = Modifier.height(16.dp))
                    Button(onClick = { cameraPermissionState.launchPermissionRequest() }) {
                        Text("Grant Permission")
                    }
                }
            }
        }
    }
}

private fun takePhoto(
    context: Context,
    imageCapture: ImageCapture,
    // Renamed callback
    onImageAvailable: (Uri) -> Unit
) {
    val photoFile = File(
        context.cacheDir,
        "petu_${System.currentTimeMillis()}.jpg"
    )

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
                // Handle error, e.g., show a toast
                println("Photo capture failed: ${exc.message}")
            }
        }
    )
}