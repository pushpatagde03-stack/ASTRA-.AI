package com.example.ui.components

import android.Manifest
import android.content.pm.PackageManager
import android.net.Uri
import android.util.Log
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DocumentScanner
import androidx.compose.material.icons.rounded.FlashOff
import androidx.compose.material.icons.rounded.FlashOn
import androidx.compose.material.icons.rounded.FlipCameraAndroid
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.R
import java.io.File

enum class ScanPromptPreset(val label: String, val defaultPrompt: String) {
    AUTO_ANSWER(
        label = "Auto Answer",
        defaultPrompt = "Scan this image carefully. Read any visible text, questions, or objects, and give a clear, direct, helpful answer."
    ),
    SOLVE_PROBLEM(
        label = "Solve",
        defaultPrompt = "Scan this problem or equation carefully and solve it step-by-step, ending with the clear final answer."
    ),
    READ_TEXT(
        label = "Read Text",
        defaultPrompt = "Extract all visible text from this scanned image accurately and summarize the key takeaways."
    ),
    EXPLAIN_TRANSLATE(
        label = "Translate",
        defaultPrompt = "Identify what is shown and translate any visible non-English text into English with a brief explanation."
    )
}

internal fun resolveScanPrompt(customQuestion: String, preset: ScanPromptPreset): String {
    val clean = customQuestion.trim()
    return if (clean.isNotEmpty()) clean else preset.defaultPrompt
}

@Composable
fun CameraScanDialog(
    initialQuestion: String = "",
    onScanAndAnswer: (imageUri: Uri, promptText: String) -> Unit,
    onAttachOnly: (imageUri: Uri, optionalPrompt: String) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    var hasCameraPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                PackageManager.PERMISSION_GRANTED
        )
    }
    var selectedPreset by remember { mutableStateOf(ScanPromptPreset.AUTO_ANSWER) }
    var customQuestion by remember(initialQuestion) { mutableStateOf(initialQuestion) }
    var useFrontCamera by remember { mutableStateOf(false) }
    var torchEnabled by remember { mutableStateOf(false) }
    var isCapturing by remember { mutableStateOf(false) }
    var cameraUnavailableReason by remember { mutableStateOf<String?>(null) }

    var boundCamera by remember { mutableStateOf<Camera?>(null) }
    var imageCapture by remember { mutableStateOf<ImageCapture?>(null) }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasCameraPermission = granted
    }

    val fallbackPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            onScanAndAnswer(uri, resolveScanPrompt(customQuestion, selectedPreset))
        }
    }

    LaunchedEffect(Unit) {
        if (!hasCameraPermission) {
            permissionLauncher.launch(Manifest.permission.CAMERA)
        }
    }

    LaunchedEffect(boundCamera, torchEnabled) {
        runCatching {
            val info = boundCamera?.cameraInfo
            if (info?.hasFlashUnit() == true) {
                boundCamera?.cameraControl?.enableTorch(torchEnabled)
            }
        }
    }

    fun capturePhoto(autoSend: Boolean) {
        val capture = imageCapture
        if (capture == null || isCapturing) return
        isCapturing = true
        val outputFile = File(
            context.applicationContext.cacheDir,
            "astra_scan_${System.currentTimeMillis()}.jpg"
        )
        val outputOptions = ImageCapture.OutputFileOptions.Builder(outputFile).build()
        capture.takePicture(
            outputOptions,
            ContextCompat.getMainExecutor(context),
            object : ImageCapture.OnImageSavedCallback {
                override fun onImageSaved(outputFileResults: ImageCapture.OutputFileResults) {
                    isCapturing = false
                    val savedUri = outputFileResults.savedUri ?: Uri.fromFile(outputFile)
                    if (autoSend) {
                        onScanAndAnswer(savedUri, resolveScanPrompt(customQuestion, selectedPreset))
                    } else {
                        onAttachOnly(savedUri, customQuestion.trim())
                    }
                }

                override fun onError(exception: ImageCaptureException) {
                    isCapturing = false
                    Log.e("CameraScanDialog", "Image capture failed", exception)
                    cameraUnavailableReason =
                        exception.localizedMessage ?: "Failed to capture image."
                }
            }
        )
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false
        )
    ) {
        BackHandler(onBack = onDismiss)

        Surface(
            modifier = Modifier.fillMaxSize(),
            color = MaterialTheme.colorScheme.background
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .imePadding()
            ) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .background(MaterialTheme.colorScheme.surfaceVariant)
                ) {
                    if (hasCameraPermission && cameraUnavailableReason == null) {
                        val previewView = remember(context) {
                            PreviewView(context).apply {
                                scaleType = PreviewView.ScaleType.FILL_CENTER
                            }
                        }

                        AndroidView(
                            factory = { previewView },
                            modifier = Modifier.fillMaxSize()
                        )

                        DisposableEffect(lifecycleOwner, useFrontCamera) {
                            val providerFuture = ProcessCameraProvider.getInstance(context)
                            val executor = ContextCompat.getMainExecutor(context)
                            var localProvider: ProcessCameraProvider? = null

                            providerFuture.addListener({
                                runCatching {
                                    val provider = providerFuture.get()
                                    localProvider = provider
                                    val preview = Preview.Builder().build().also {
                                        it.surfaceProvider = previewView.surfaceProvider
                                    }
                                    val captureUseCase = ImageCapture.Builder()
                                        .setCaptureMode(ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY)
                                        .build()
                                    val preferredSelector = if (useFrontCamera) {
                                        CameraSelector.DEFAULT_FRONT_CAMERA
                                    } else {
                                        CameraSelector.DEFAULT_BACK_CAMERA
                                    }
                                    val resolvedSelector = when {
                                        provider.hasCamera(preferredSelector) -> preferredSelector
                                        provider.hasCamera(CameraSelector.DEFAULT_BACK_CAMERA) ->
                                            CameraSelector.DEFAULT_BACK_CAMERA
                                        provider.hasCamera(CameraSelector.DEFAULT_FRONT_CAMERA) ->
                                            CameraSelector.DEFAULT_FRONT_CAMERA
                                        else -> error(context.getString(R.string.scan_camera_unavailable))
                                    }
                                    provider.unbindAll()
                                    val camera = provider.bindToLifecycle(
                                        lifecycleOwner,
                                        resolvedSelector,
                                        preview,
                                        captureUseCase
                                    )
                                    imageCapture = captureUseCase
                                    boundCamera = camera
                                    torchEnabled = false
                                }.onFailure { err ->
                                    Log.e("CameraScanDialog", "Failed to start CameraX", err)
                                    cameraUnavailableReason =
                                        err.localizedMessage ?: context.getString(R.string.scan_camera_unavailable)
                                }
                            }, executor)

                            onDispose {
                                runCatching { localProvider?.unbindAll() }
                                boundCamera = null
                                imageCapture = null
                            }
                        }

                        ScannerReticleOverlay(modifier = Modifier.fillMaxSize())
                    } else if (!hasCameraPermission) {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(28.dp),
                            verticalArrangement = Arrangement.Center,
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Surface(
                                shape = CircleShape,
                                color = MaterialTheme.colorScheme.primaryContainer,
                                modifier = Modifier.size(64.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.Rounded.CameraAlt,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(30.dp)
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.height(16.dp))
                            Text(
                                text = stringResource(R.string.scan_permission_title),
                                style = MaterialTheme.typography.titleLarge,
                                textAlign = TextAlign.Center
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = stringResource(R.string.scan_permission_body),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center
                            )
                            Spacer(modifier = Modifier.height(20.dp))
                            Button(
                                onClick = { permissionLauncher.launch(Manifest.permission.CAMERA) },
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("grant_camera_permission_button")
                            ) {
                                Text(stringResource(R.string.scan_permission_grant))
                            }
                        }
                    } else {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(28.dp),
                            verticalArrangement = Arrangement.Center,
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.DocumentScanner,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(44.dp)
                            )
                            Spacer(modifier = Modifier.height(12.dp))
                            Text(
                                text = cameraUnavailableReason
                                    ?: stringResource(R.string.scan_camera_unavailable),
                                style = MaterialTheme.typography.bodyLarge,
                                textAlign = TextAlign.Center
                            )
                            Spacer(modifier = Modifier.height(16.dp))
                            Button(
                                onClick = {
                                    fallbackPickerLauncher.launch(
                                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                    )
                                },
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("scan_pick_fallback_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Image,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(stringResource(R.string.scan_pick_fallback))
                            }
                        }
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .statusBarsPadding()
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(
                            onClick = onDismiss,
                            colors = IconButtonDefaults.iconButtonColors(
                                containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.9f),
                                contentColor = MaterialTheme.colorScheme.onSurface
                            ),
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("close_scan_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = "Close scanner"
                            )
                        }

                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = MaterialTheme.colorScheme.surface.copy(alpha = 0.9f)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.DocumentScanner,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = stringResource(R.string.scan_answer),
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            if (boundCamera?.cameraInfo?.hasFlashUnit() == true) {
                                IconButton(
                                    onClick = { torchEnabled = !torchEnabled },
                                    colors = IconButtonDefaults.iconButtonColors(
                                        containerColor = if (torchEnabled) {
                                            MaterialTheme.colorScheme.primaryContainer
                                        } else {
                                            MaterialTheme.colorScheme.surface.copy(alpha = 0.9f)
                                        },
                                        contentColor = if (torchEnabled) {
                                            MaterialTheme.colorScheme.primary
                                        } else {
                                            MaterialTheme.colorScheme.onSurface
                                        }
                                    ),
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .testTag("toggle_torch_button")
                                ) {
                                    Icon(
                                        imageVector = if (torchEnabled) {
                                            Icons.Rounded.FlashOn
                                        } else {
                                            Icons.Rounded.FlashOff
                                        },
                                        contentDescription = "Toggle flashlight"
                                    )
                                }
                            }
                            IconButton(
                                onClick = { useFrontCamera = !useFrontCamera },
                                colors = IconButtonDefaults.iconButtonColors(
                                    containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.9f),
                                    contentColor = MaterialTheme.colorScheme.onSurface
                                ),
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("flip_camera_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.FlipCameraAndroid,
                                    contentDescription = "Switch camera"
                                )
                            }
                        }
                    }
                }

                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    tonalElevation = 3.dp,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .navigationBarsPadding(),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(
                            modifier = Modifier
                                .widthIn(max = 720.dp)
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 14.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                ScanPromptPreset.entries.forEach { preset ->
                                    FilterChip(
                                        selected = selectedPreset == preset,
                                        onClick = { selectedPreset = preset },
                                        label = { Text(preset.label) },
                                        modifier = Modifier.testTag("scan_preset_${preset.name.lowercase()}")
                                    )
                                }
                            }

                            OutlinedTextField(
                                value = customQuestion,
                                onValueChange = { customQuestion = it },
                                placeholder = {
                                    Text(stringResource(R.string.scan_question_hint))
                                },
                                singleLine = true,
                                shape = MaterialTheme.shapes.large,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("scan_question_input")
                            )

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                OutlinedButton(
                                    onClick = { capturePhoto(autoSend = false) },
                                    enabled = hasCameraPermission && imageCapture != null && !isCapturing,
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .testTag("scan_attach_only_button")
                                ) {
                                    Text(stringResource(R.string.scan_attach_only))
                                }

                                Button(
                                    onClick = { capturePhoto(autoSend = true) },
                                    enabled = hasCameraPermission && imageCapture != null && !isCapturing,
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 48.dp)
                                        .testTag("capture_scan_button")
                                ) {
                                    if (isCapturing) {
                                        CircularProgressIndicator(
                                            modifier = Modifier.size(18.dp),
                                            strokeWidth = 2.dp,
                                            color = MaterialTheme.colorScheme.onPrimary
                                        )
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text("Scanning…")
                                    } else {
                                        Icon(
                                            imageVector = Icons.Rounded.AutoAwesome,
                                            contentDescription = null,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text(stringResource(R.string.scan_capture_answer))
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ScannerReticleOverlay(modifier: Modifier = Modifier) {
    val frameColor = MaterialTheme.colorScheme.primary
    val subtleColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.75f)
    Canvas(modifier = modifier) {
        val boxW = size.width * 0.76f
        val boxH = size.height * 0.50f
        val left = (size.width - boxW) / 2f
        val top = (size.height - boxH) / 2f
        val right = left + boxW
        val bottom = top + boxH
        val cornerLen = (minOf(boxW, boxH) * 0.14f).coerceAtLeast(24f)
        val strokePx = 7f

        val corners = listOf(
            Offset(left, top) to Offset(left + cornerLen, top),
            Offset(left, top) to Offset(left, top + cornerLen),
            Offset(right, top) to Offset(right - cornerLen, top),
            Offset(right, top) to Offset(right, top + cornerLen),
            Offset(left, bottom) to Offset(left + cornerLen, bottom),
            Offset(left, bottom) to Offset(left, bottom - cornerLen),
            Offset(right, bottom) to Offset(right - cornerLen, bottom),
            Offset(right, bottom) to Offset(right, bottom - cornerLen)
        )
        corners.forEach { (start, end) ->
            drawLine(
                color = subtleColor,
                start = start,
                end = end,
                strokeWidth = strokePx + 3f,
                cap = StrokeCap.Round
            )
            drawLine(
                color = frameColor,
                start = start,
                end = end,
                strokeWidth = strokePx,
                cap = StrokeCap.Round
            )
        }
    }
}
