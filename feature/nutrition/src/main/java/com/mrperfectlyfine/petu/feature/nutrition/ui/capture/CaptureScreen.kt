package com.mrperfectlyfine.petu.feature.nutrition.ui.capture

import com.mrperfectlyfine.petu.core.designsystem.components.PetuActionButton

import android.Manifest
import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.speech.RecognizerIntent
import android.view.OrientationEventListener
import android.view.Surface
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.Preview
import androidx.camera.core.resolutionselector.AspectRatioStrategy
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.outlined.Bookmark
import androidx.compose.material.icons.outlined.Comment
import androidx.compose.material.icons.outlined.FlashlightOff
import androidx.compose.material.icons.outlined.FlashlightOn
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material.icons.outlined.TextFields
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.mrperfectlyfine.petu.core.designsystem.components.PetuOutlinedPillButton
import com.mrperfectlyfine.petu.core.designsystem.components.PetuTopBar
import com.mrperfectlyfine.petu.core.designsystem.components.PetuPillButton
import com.mrperfectlyfine.petu.core.designsystem.theme.PetuInkMuted
import com.mrperfectlyfine.petu.core.common.PetuDiagnostics
import com.mrperfectlyfine.petu.feature.nutrition.ui.capture.components.CameraPreview
import com.google.accompanist.permissions.ExperimentalPermissionsApi
import com.google.accompanist.permissions.isGranted
import com.google.accompanist.permissions.rememberPermissionState
import com.google.accompanist.permissions.shouldShowRationale
import java.io.File
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

@OptIn(ExperimentalPermissionsApi::class)
@Composable
fun CaptureScreen(
    onNavigateBack: () -> Unit,
    onNavigateToTextInput: () -> Unit,
    onNavigateToSavedMeals: () -> Unit,
    onTextAnalysisComplete: (String) -> Unit,
    onTextAnalysisQueued: () -> Unit,
    textViewModel: TextInputViewModel = hiltViewModel(),
) {
    val context = LocalContext.current
    val lifecycleOwner = androidx.lifecycle.compose.LocalLifecycleOwner.current
    val hasCameraHardware = remember(context) {
        context.packageManager.hasSystemFeature(PackageManager.FEATURE_CAMERA_ANY)
    }
    var cameraRequestDenied by rememberSaveable { mutableStateOf(false) }
    val cameraPermissionState = rememberPermissionState(
        permission = Manifest.permission.CAMERA,
        onPermissionResult = { granted -> cameraRequestDenied = !granted },
    )
    val openCameraSettings = cameraRequestDenied &&
        !cameraPermissionState.status.isGranted && !cameraPermissionState.status.shouldShowRationale
    fun requestCameraAccess() {
        if (!hasCameraHardware) return
        if (openCameraSettings) {
            context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                data = Uri.fromParts("package", context.packageName, null)
            })
        } else {
            cameraPermissionState.launchPermissionRequest()
        }
    }
    val textUiState by textViewModel.uiState.collectAsStateWithLifecycle()
    val photoSupported by textViewModel.photoAnalysisSupported.collectAsStateWithLifecycle(initialValue = false)
    var description by rememberSaveable { mutableStateOf("") }
    var photoDescription by rememberSaveable { mutableStateOf("") }
    var photoDescriptionDraft by rememberSaveable { mutableStateOf<String?>(null) }
    fun analyzePhoto(uri: Uri) = textViewModel.performImageAnalysis(uri, description = photoDescription)

    photoDescriptionDraft?.let { draft ->
        AlertDialog(
            onDismissRequest = { photoDescriptionDraft = null },
            title = { Text("Describe the meal photo") },
            text = {
                OutlinedTextField(
                    value = draft,
                    onValueChange = { photoDescriptionDraft = it.take(1_000) },
                    label = { Text("Meal details (optional)") },
                    placeholder = { Text("e.g. apple juice, no added sugar") },
                    maxLines = 4,
                    modifier = Modifier.fillMaxWidth(),
                )
            },
            confirmButton = {
                PetuPillButton("Save", onClick = {
                    photoDescription = draft.trim()
                    photoDescriptionDraft = null
                })
            },
            dismissButton = {
                PetuOutlinedPillButton("Cancel", onClick = { photoDescriptionDraft = null })
            },
        )
    }

    var voiceError by rememberSaveable { mutableStateOf<String?>(null) }
    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) {
        onTextAnalysisQueued()
    }
    fun finishQueuedAnalysis() {
        val needsPermission =
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
                PackageManager.PERMISSION_GRANTED
        if (needsPermission) {
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            onTextAnalysisQueued()
        }
    }

    LaunchedEffect(textViewModel) {
        textViewModel.navigationEvent.collect { event ->
            when (event) {
                is TextInputNavigationEvent.Completed -> onTextAnalysisComplete(event.resultJson)
                is TextInputNavigationEvent.Queued -> finishQueuedAnalysis()
            }
        }
    }

    val mealPhotoResolution = remember {
        ResolutionSelector.Builder()
            .setAspectRatioStrategy(AspectRatioStrategy.RATIO_4_3_FALLBACK_AUTO_STRATEGY)
            .build()
    }
    val imageCapture = remember(mealPhotoResolution) {
        ImageCapture.Builder().setResolutionSelector(mealPhotoResolution).build()
    }
    val preview = remember(mealPhotoResolution) {
        Preview.Builder().setResolutionSelector(mealPhotoResolution).build()
    }

    var camera by remember { mutableStateOf<Camera?>(null) }
    var cameraProvider by remember { mutableStateOf<ProcessCameraProvider?>(null) }
    var cameraError by remember { mutableStateOf<String?>(null) }
    var torchEnabled by remember { mutableStateOf(false) }

    val view = LocalView.current
    DisposableEffect(imageCapture, lifecycleOwner, camera, cameraPermissionState.status.isGranted, photoSupported) {
        imageCapture.targetRotation = view.display?.rotation ?: Surface.ROTATION_0
        val orientation = object : OrientationEventListener(context) {
            override fun onOrientationChanged(degrees: Int) {
                mealPhotoRotation(degrees)?.let { imageCapture.targetRotation = it }
            }
        }
        fun updateListener() {
            if (camera != null && cameraPermissionState.status.isGranted && photoSupported &&
                lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED) &&
                orientation.canDetectOrientation()
            ) orientation.enable() else orientation.disable()
        }
        val observer = LifecycleEventObserver { _, _ -> updateListener() }
        lifecycleOwner.lifecycle.addObserver(observer)
        updateListener()
        onDispose {
            orientation.disable()
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    LaunchedEffect(cameraPermissionState.status.isGranted, photoSupported, lifecycleOwner, hasCameraHardware) {
        camera = null
        torchEnabled = false
        cameraError = null
        try {
            cameraProvider?.unbindAll()
            if (hasCameraHardware && cameraPermissionState.status.isGranted && photoSupported) {
                val provider = context.getCameraProvider()
                cameraProvider = provider
                val selector = when {
                    provider.hasCamera(CameraSelector.DEFAULT_BACK_CAMERA) -> CameraSelector.DEFAULT_BACK_CAMERA
                    provider.hasCamera(CameraSelector.DEFAULT_FRONT_CAMERA) -> CameraSelector.DEFAULT_FRONT_CAMERA
                    else -> null
                }
                if (selector == null) {
                    cameraError = CAMERA_UNAVAILABLE
                    return@LaunchedEffect
                }
                camera = provider.bindToLifecycle(lifecycleOwner, selector, preview, imageCapture)
                torchEnabled = camera?.cameraInfo?.torchState?.value == androidx.camera.core.TorchState.ON
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            camera = null
            cameraError = CAMERA_UNAVAILABLE
            PetuDiagnostics.failure("nutrition.camera", "bind_failed", error)
        }
    }

    DisposableEffect(cameraProvider) {
        val provider = cameraProvider
        onDispose {
            try { provider?.unbindAll() }
            catch (error: Exception) { PetuDiagnostics.failure("nutrition.camera", "unbind_failed", error) }
        }
    }

    // The torch is a temporary capture aid, never state that should leak into the
    // next screen or stay on after the camera composable leaves the composition.
    DisposableEffect(camera) {
        val boundCamera = camera
        onDispose {
            boundCamera?.cameraControl?.enableTorch(false)
            torchEnabled = false
        }
    }

    val galleryLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent(),
    ) { uri: Uri? ->
        uri?.let(::analyzePhoto)
    }

    val voiceLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult(),
    ) { result ->
        if (result.resultCode != Activity.RESULT_OK) return@rememberLauncherForActivityResult
        val spoken = firstVoiceMealDescription(
            result.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS),
        ).orEmpty()
        if (spoken.isNotBlank()) {
            voiceError = null
            description = spoken
            textViewModel.performTextAnalysis(spoken)
        }
    }

    fun startVoiceInput() {
        voiceError = null
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_PROMPT, "Describe your meal")
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
        }
        try {
            voiceLauncher.launch(intent)
        } catch (_: ActivityNotFoundException) {
            val message = "Voice input isn't available on this device."
            voiceError = message
            Toast.makeText(context, message, Toast.LENGTH_LONG).show()
        }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
    ) { padding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
        ) {
            if (photoSupported) {
                Box(Modifier.matchParentSize().background(Color.Black))
                if (camera != null) {
                    val previewAspectRatio = if (LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE) {
                        4f / 3f
                    } else {
                        3f / 4f
                    }
                    CameraPreview(
                        preview = preview,
                        modifier = Modifier.matchParentSize()
                            .padding(top = 72.dp)
                            .wrapContentSize(Alignment.TopCenter)
                            .aspectRatio(previewAspectRatio),
                    )
                }
                Column(
                    modifier = Modifier.align(Alignment.Center)
                        .padding(horizontal = 24.dp, vertical = 72.dp)
                        .verticalScroll(rememberScrollState()),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    if (!hasCameraHardware || cameraError != null) {
                        Text(
                            cameraError ?: CAMERA_UNAVAILABLE,
                            color = Color.White,
                            style = MaterialTheme.typography.bodyLarge,
                            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                        )
                    } else if (!cameraPermissionState.status.isGranted) {
                        Text(
                            "Allow camera access to take a meal photo. You can still use the options below.",
                            color = Color.White,
                            style = MaterialTheme.typography.bodyLarge,
                            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                        )
                        PetuPillButton(
                            text = if (openCameraSettings) "Open camera settings" else "Allow camera access",
                            enabled = hasCameraHardware && !textUiState.isLoading,
                            onClick = ::requestCameraAccess,
                        )
                    }
                    (textUiState.error ?: voiceError)?.let { message ->
                        Text(
                            message,
                            color = Color.White,
                            style = MaterialTheme.typography.bodyMedium,
                            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                        )
                    }
                }
                CameraTopControls(
                    onNavigateBack = onNavigateBack,
                    onDescribePhoto = { photoDescriptionDraft = photoDescription },
                    hasPhotoDescription = photoDescription.isNotEmpty(),
                    canDescribePhoto = !textUiState.isLoading,
                    hasFlash = camera?.cameraInfo?.hasFlashUnit() == true,
                    torchEnabled = torchEnabled,
                    onTorchToggle = {
                        val enabled = !torchEnabled
                        torchEnabled = enabled
                        camera?.cameraControl?.enableTorch(enabled)
                    },
                    modifier = Modifier.align(Alignment.TopCenter),
                )
                Row(
                    modifier = Modifier.align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .padding(bottom = 8.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    CaptureActionButton(
                        onClick = { galleryLauncher.launch("image/*") },
                        enabled = photoSupported && !textUiState.isLoading,
                        icon = {
                            Icon(
                                Icons.Outlined.PhotoLibrary,
                                contentDescription = "Select from gallery",
                                modifier = Modifier.size(30.dp),
                                tint = Color.White,
                            )
                        },
                    )
                    CaptureActionButton(
                        onClick = onNavigateToSavedMeals,
                        icon = {
                            Icon(
                                Icons.Outlined.Bookmark,
                                contentDescription = "Open favourite meals",
                                modifier = Modifier.size(30.dp),
                                tint = Color.White,
                            )
                        },
                    )
                    ShutterButton(
                        enabled = hasCameraHardware && cameraPermissionState.status.isGranted &&
                            camera != null && !textUiState.isLoading,
                        onClick = {
                            val notes = photoDescription
                            takePhoto(context, imageCapture) { uri ->
                                textViewModel.performImageAnalysis(uri, description = notes)
                            }
                        },
                    )
                    CaptureActionButton(
                        onClick = onNavigateToTextInput,
                        icon = {
                            Icon(
                                Icons.Outlined.TextFields,
                                contentDescription = "Describe meal with text",
                                modifier = Modifier.size(30.dp),
                                tint = Color.White,
                            )
                        },
                    )
                    CaptureActionButton(
                        onClick = { startVoiceInput() },
                        enabled = !textUiState.isLoading,
                        icon = {
                            Icon(
                                Icons.Outlined.Mic,
                                contentDescription = "Describe meal with voice",
                                modifier = Modifier.size(30.dp),
                                tint = Color.White,
                            )
                        },
                    )
                }
            } else {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .imePadding()
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 24.dp)
                        .padding(top = 4.dp, bottom = 24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    PetuTopBar(title = "Add a meal", onNavigateBack = onNavigateBack)
                    Spacer(Modifier.height(8.dp))
                    Text(
                        "The selected model supports text only. Describe your meal by text or voice, or select a text-and-image model for photos.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = PetuInkMuted,
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                    )
                    Spacer(Modifier.height(20.dp))

                    OutlinedTextField(
                        value = description,
                        onValueChange = {
                            voiceError = null
                            description = it.take(1_000)
                        },
                        label = { Text("Describe your meal") },
                        placeholder = { Text("e.g. two eggs, toast and coffee") },
                        minLines = 4,
                        maxLines = 6,
                        enabled = !textUiState.isLoading,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    (textUiState.error ?: voiceError)?.let { message ->
                        Text(
                            message,
                            color = MaterialTheme.colorScheme.error,
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
                        )
                    }
                    Spacer(Modifier.height(12.dp))
                    PetuPillButton(
                        text = if (textUiState.isLoading) "Analyzing…" else "Analyze description",
                        onClick = { textViewModel.performTextAnalysis(description.trim()) },
                        enabled = description.isNotBlank() && !textUiState.isLoading,
                        modifier = Modifier.fillMaxWidth(),
                    )

                    Spacer(Modifier.height(22.dp))
                    Text("or", style = MaterialTheme.typography.labelMedium, color = PetuInkMuted)
                    Spacer(Modifier.height(14.dp))

                    PetuPillButton(
                        text = if (textUiState.isLoading) "Listening / analyzing…" else "Describe with voice",
                        onClick = { startVoiceInput() },
                        enabled = !textUiState.isLoading,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Spacer(Modifier.height(10.dp))
                    PetuOutlinedPillButton(
                        text = "Take a photo",
                        enabled = hasCameraHardware && photoSupported && !textUiState.isLoading,
                        onClick = ::requestCameraAccess,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Spacer(Modifier.height(10.dp))
                    PetuOutlinedPillButton(
                        text = "Upload from gallery",
                        enabled = photoSupported && !textUiState.isLoading,
                        onClick = { galleryLauncher.launch("image/*") },
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Spacer(Modifier.height(10.dp))
                    PetuActionButton(onClick = onNavigateToSavedMeals) {
                        Text("Choose a saved meal")
                    }
                }
            }
        }
    }
}

@Composable
private fun CameraTopControls(
    onNavigateBack: () -> Unit,
    onDescribePhoto: () -> Unit,
    hasPhotoDescription: Boolean,
    canDescribePhoto: Boolean,
    hasFlash: Boolean,
    torchEnabled: Boolean,
    onTorchToggle: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CameraOverlayButton(onClick = onNavigateBack) {
            Icon(
                Icons.AutoMirrored.Filled.ArrowBack,
                contentDescription = "Back to Nutrition",
                tint = Color.White,
            )
        }

        CameraOverlayButton(onClick = onDescribePhoto, enabled = canDescribePhoto) {
            Icon(
                Icons.Outlined.Comment,
                contentDescription = if (hasPhotoDescription) "Edit meal photo description" else "Add meal photo description",
                tint = if (hasPhotoDescription) MaterialTheme.colorScheme.primaryContainer else Color.White,
            )
        }

        if (hasFlash) {
            CameraOverlayButton(onClick = onTorchToggle) {
                Icon(
                    imageVector = if (torchEnabled) Icons.Outlined.FlashlightOn else Icons.Outlined.FlashlightOff,
                    contentDescription = if (torchEnabled) "Turn flash off" else "Turn flash on",
                    tint = Color.White,
                )
            }
        } else {
            Spacer(modifier = Modifier.size(48.dp))
        }
    }
}

@Composable
private fun CameraOverlayButton(
    onClick: () -> Unit,
    enabled: Boolean = true,
    content: @Composable () -> Unit,
) {
    IconButton(
        onClick = onClick,
        enabled = enabled,
        modifier = Modifier
            .size(48.dp)
            .background(Color.Black.copy(alpha = 0.45f), CircleShape),
    ) {
        content()
    }
}

@Composable
private fun CaptureActionButton(
    onClick: () -> Unit,
    icon: @Composable () -> Unit,
    enabled: Boolean = true,
) {
    IconButton(
        onClick = onClick,
        enabled = enabled,
        modifier = Modifier
            .size(48.dp)
            .background(Color.Black.copy(alpha = 0.5f), CircleShape),
    ) {
        icon()
    }
}

private const val CAMERA_UNAVAILABLE = "Camera isn't available. Use a photo from your gallery, text or voice."

private suspend fun Context.getCameraProvider(): ProcessCameraProvider =
    suspendCancellableCoroutine { continuation ->
        ProcessCameraProvider.getInstance(this).also { future ->
            future.addListener(
                {
                    if (continuation.isActive) {
                        try { continuation.resume(future.get()) }
                        catch (error: Exception) { continuation.resumeWithException(error) }
                    }
                },
                ContextCompat.getMainExecutor(this),
            )
        }
    }

@Composable
private fun ShutterButton(onClick: () -> Unit, enabled: Boolean = true) {
    Box(
        modifier = Modifier
            .size(56.dp)
            .semantics { contentDescription = "Take meal photo" }
            .clip(CircleShape)
            .background(Color.Black.copy(alpha = 0.5f))
            .clickable(enabled = enabled, onClick = onClick)
            .border(4.dp, Color.White, CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .size(42.dp)
                .clip(CircleShape)
                .background(Color.White),
        )
    }
}

private fun takePhoto(
    context: Context,
    imageCapture: ImageCapture,
    onImageAvailable: (Uri) -> Unit,
) {
    val photoFile = File(context.cacheDir, "petu_${System.currentTimeMillis()}.jpg")
    val outputOptions = ImageCapture.OutputFileOptions.Builder(photoFile).build()
    imageCapture.takePicture(
        outputOptions,
        context.mainExecutor,
        object : ImageCapture.OnImageSavedCallback {
            override fun onImageSaved(output: ImageCapture.OutputFileResults) {
                onImageAvailable(Uri.fromFile(photoFile))
            }

            override fun onError(exc: ImageCaptureException) {
                PetuDiagnostics.failure("nutrition.camera", "capture_failed", exc)
                Toast.makeText(context, "Couldn't take a photo. Try again or use the gallery.", Toast.LENGTH_LONG).show()
            }
        },
    )
}

internal fun firstVoiceMealDescription(results: List<String>?): String? =
    results
        .orEmpty()
        .asSequence()
        .map(String::trim)
        .firstOrNull(String::isNotBlank)
