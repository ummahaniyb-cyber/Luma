package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.ColorMatrixColorFilter
import android.graphics.Matrix
import android.graphics.RenderEffect
import android.os.Build
import android.view.ViewGroup
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.Cameraswitch
import androidx.compose.material.icons.rounded.FlashAuto
import androidx.compose.material.icons.rounded.FlashOff
import androidx.compose.material.icons.rounded.FlashOn
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.R
import com.example.data.local.AlbumWithStats
import com.example.media.FilterEngine
import com.example.model.BuiltInFilters
import com.example.model.FilterPreset
import com.example.ui.components.AlbumPickerSheet
import com.example.ui.components.FilterPresetStrip
import com.example.ui.components.TextInputDialog
import com.example.ui.components.photoModelOrSample
import com.example.ui.theme.CameraCanvas
import com.example.ui.theme.CameraInk
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

@Composable
fun CameraScreen(
    presets: List<FilterPreset>,
    selectedFilterId: String,
    albums: List<AlbumWithStats>,
    selectedAlbumId: String?,
    samplePreviewPath: String?,
    onSelectFilter: (FilterPreset) -> Unit,
    onSelectAlbum: (String) -> Unit,
    onCreateAlbum: (String, (String) -> Unit) -> Unit,
    onCaptured: (android.graphics.Bitmap, FilterPreset, String?) -> Unit,
    onCaptureError: (String) -> Unit,
    onPickFromGallery: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val haptic = LocalHapticFeedback.current
    val coroutineScope = rememberCoroutineScope()

    var hasCameraPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                PackageManager.PERMISSION_GRANTED
        )
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        hasCameraPermission = granted
    }

    LaunchedEffect(Unit) {
        if (!hasCameraPermission) {
            permissionLauncher.launch(Manifest.permission.CAMERA)
        }
    }

    if (!hasCameraPermission) {
        CameraPermissionScreen(
            onRequestPermission = { permissionLauncher.launch(Manifest.permission.CAMERA) },
            onPickFromGallery = onPickFromGallery,
            modifier = modifier,
        )
        return
    }

    val activePreset = remember(presets, selectedFilterId) {
        presets.firstOrNull { it.id == selectedFilterId } ?: BuiltInFilters.ORIGINAL
    }

    var lensFacing by remember { mutableIntStateOf(CameraSelector.LENS_FACING_BACK) }
    var flashMode by remember { mutableIntStateOf(ImageCapture.FLASH_MODE_OFF) }
    var showAlbumSheet by remember { mutableStateOf(false) }
    var showCreateAlbumDialog by remember { mutableStateOf(false) }
    var isCapturing by remember { mutableStateOf(false) }

    val flashOverlayAlpha = remember { Animatable(0f) }
    val shutterScale = remember { Animatable(1f) }

    val previewView = remember {
        PreviewView(context).apply {
            implementationMode = PreviewView.ImplementationMode.COMPATIBLE
            scaleType = PreviewView.ScaleType.FILL_CENTER
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT,
            )
        }
    }

    val imageCapture = remember(flashMode) {
        ImageCapture.Builder()
            .setCaptureMode(ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY)
            .setFlashMode(flashMode)
            .build()
    }

    // Bind CameraX whenever lens facing or flash mode changes
    LaunchedEffect(lensFacing, imageCapture, lifecycleOwner) {
        val providerFuture = ProcessCameraProvider.getInstance(context)
        providerFuture.addListener(
            {
                try {
                    val provider = providerFuture.get()
                    val preview = Preview.Builder().build().also {
                        it.surfaceProvider = previewView.surfaceProvider
                    }
                    val selector = CameraSelector.Builder()
                        .requireLensFacing(lensFacing)
                        .build()
                    provider.unbindAll()
                    provider.bindToLifecycle(lifecycleOwner, selector, preview, imageCapture)
                } catch (_: Exception) {
                    onCaptureError("Camera unavailable on this device")
                }
            },
            ContextCompat.getMainExecutor(context),
        )
    }

    DisposableEffect(Unit) {
        onDispose {
            try {
                ProcessCameraProvider.getInstance(context).get().unbindAll()
            } catch (_: Exception) {
            }
        }
    }

    // Apply live hardware-accelerated filter effect on API 31+
    LaunchedEffect(activePreset) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val effect = if (activePreset.params.isIdentity) {
                null
            } else {
                val cm = FilterEngine.buildColorMatrix(activePreset.params)
                RenderEffect.createColorFilterEffect(ColorMatrixColorFilter(cm))
            }
            previewView.setRenderEffect(effect)
        }
    }

    val targetAlbumName = albums.firstOrNull { it.id == selectedAlbumId }?.name ?: "Camera Roll"
    val errorCaptureText = stringResource(R.string.camera_error_capture)

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(CameraCanvas),
    ) {
        AndroidView(
            factory = { previewView },
            modifier = Modifier.fillMaxSize(),
        )

        // Subtle API 24–30 color tint approximation so older phones still feel the selected look
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S && !activePreset.params.isIdentity) {
            val warm = activePreset.params.warmth
            val overlayColor = when {
                activePreset.params.saturation <= -0.9f -> Color.Gray.copy(alpha = 0.22f)
                warm > 0.1f -> Color(0xFFFFA76B).copy(alpha = (warm * 0.22f).coerceIn(0f, 0.18f))
                warm < -0.1f -> Color(0xFF4ECDC4).copy(alpha = (-warm * 0.22f).coerceIn(0f, 0.18f))
                else -> Color.Transparent
            }
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(overlayColor),
            )
        }

        // Live radial vignette overlay matching FilterEngine output
        if (activePreset.params.vignette > 0.01f) {
            val alpha = (activePreset.params.vignette * 0.72f).coerceIn(0f, 0.8f)
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.radialGradient(
                            colorStops = arrayOf(
                                0.35f to Color.Transparent,
                                0.74f to Color.Black.copy(alpha = alpha * 0.25f),
                                1.0f to Color.Black.copy(alpha = alpha),
                            )
                        )
                    ),
            )
        }

        // Top controls bar
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.TopCenter)
                .background(
                    Brush.verticalGradient(
                        listOf(Color.Black.copy(alpha = 0.68f), Color.Transparent),
                    )
                )
                .statusBarsPadding()
                .padding(horizontal = 12.dp, vertical = 10.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth(),
            ) {
                IconButton(
                    onClick = {
                        flashMode = when (flashMode) {
                            ImageCapture.FLASH_MODE_OFF -> ImageCapture.FLASH_MODE_ON
                            ImageCapture.FLASH_MODE_ON -> ImageCapture.FLASH_MODE_AUTO
                            else -> ImageCapture.FLASH_MODE_OFF
                        }
                    },
                    modifier = Modifier.testTag("camera_flash_button"),
                ) {
                    Icon(
                        imageVector = when (flashMode) {
                            ImageCapture.FLASH_MODE_ON -> Icons.Rounded.FlashOn
                            ImageCapture.FLASH_MODE_AUTO -> Icons.Rounded.FlashAuto
                            else -> Icons.Rounded.FlashOff
                        },
                        contentDescription = stringResource(R.string.camera_flash),
                        tint = if (flashMode == ImageCapture.FLASH_MODE_OFF) CameraInk else MaterialTheme.colorScheme.tertiary,
                    )
                }

                // Target album pill
                Surface(
                    onClick = { showAlbumSheet = true },
                    color = Color.Black.copy(alpha = 0.5f),
                    shape = RoundedCornerShape(999.dp),
                    modifier = Modifier.testTag("camera_album_selector"),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Folder,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.secondary,
                            modifier = Modifier.size(16.dp),
                        )
                        Text(
                            text = targetAlbumName,
                            style = MaterialTheme.typography.labelLarge,
                            color = CameraInk,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }

                // Active filter label pill
                Surface(
                    color = Color.Black.copy(alpha = 0.5f),
                    shape = RoundedCornerShape(999.dp),
                ) {
                    Text(
                        text = activePreset.name.uppercase(),
                        style = MaterialTheme.typography.labelSmall,
                        color = if (activePreset.params.isIdentity) CameraInk.copy(alpha = 0.78f) else MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                    )
                }
            }
        }

        // Bottom live filter strip + shutter dock
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.BottomCenter)
                .background(
                    Brush.verticalGradient(
                        listOf(Color.Transparent, Color.Black.copy(alpha = 0.85f)),
                    )
                )
                .padding(top = 24.dp, bottom = 20.dp),
        ) {
            FilterPresetStrip(
                presets = presets,
                selectedPresetId = activePreset.id,
                previewModel = photoModelOrSample(samplePreviewPath),
                onDarkOverlay = true,
                onSelect = onSelectFilter,
            )

            Spacer(modifier = Modifier.height(16.dp))

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceEvenly,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Surface(
                    onClick = onPickFromGallery,
                    color = Color.White.copy(alpha = 0.14f),
                    shape = CircleShape,
                    modifier = Modifier
                        .size(52.dp)
                        .testTag("camera_gallery_button"),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Rounded.PhotoLibrary,
                            contentDescription = stringResource(R.string.feed_pick_photos),
                            tint = CameraInk,
                            modifier = Modifier.size(22.dp),
                        )
                    }
                }

                // Tactile shutter ring
                Box(
                    modifier = Modifier
                        .size(78.dp)
                        .graphicsLayer {
                            scaleX = shutterScale.value
                            scaleY = shutterScale.value
                        }
                        .clip(CircleShape)
                        .border(3.5.dp, CameraInk, CircleShape)
                        .clickable(enabled = !isCapturing) {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            isCapturing = true
                            coroutineScope.launch {
                                shutterScale.animateTo(0.86f, spring(stiffness = Spring.StiffnessHigh))
                                shutterScale.animateTo(1f, spring(dampingRatio = Spring.DampingRatioMediumBouncy))
                                flashOverlayAlpha.snapTo(0.8f)
                                flashOverlayAlpha.animateTo(0f, tween(220))
                            }

                            val tempFile = File(context.cacheDir, "cam_${System.currentTimeMillis()}.jpg")
                            val outputOptions = ImageCapture.OutputFileOptions.Builder(tempFile).build()
                            imageCapture.takePicture(
                                outputOptions,
                                ContextCompat.getMainExecutor(context),
                                object : ImageCapture.OnImageSavedCallback {
                                    override fun onImageSaved(outputFileResults: ImageCapture.OutputFileResults) {
                                        coroutineScope.launch {
                                            val decoded = withContext(Dispatchers.IO) {
                                                val bmp = FilterEngine.decodeOrientedBitmap(tempFile, maxDimension = 2048)
                                                tempFile.delete()
                                                if (bmp != null && lensFacing == CameraSelector.LENS_FACING_FRONT) {
                                                    val m = Matrix().apply { preScale(-1f, 1f) }
                                                    val mirrored = android.graphics.Bitmap.createBitmap(
                                                        bmp, 0, 0, bmp.width, bmp.height, m, true
                                                    )
                                                    if (mirrored != bmp) bmp.recycle()
                                                    mirrored
                                                } else {
                                                    bmp
                                                }
                                            }
                                            isCapturing = false
                                            if (decoded != null) {
                                                onCaptured(decoded, activePreset, selectedAlbumId)
                                            } else {
                                                onCaptureError(errorCaptureText)
                                            }
                                        }
                                    }

                                    override fun onError(exception: ImageCaptureException) {
                                        tempFile.delete()
                                        isCapturing = false
                                        onCaptureError(errorCaptureText)
                                    }
                                },
                            )
                        }
                        .testTag("camera_shutter_button"),
                    contentAlignment = Alignment.Center,
                ) {
                    Box(
                        modifier = Modifier
                            .size(60.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.primary),
                    )
                }

                Surface(
                    onClick = {
                        lensFacing = if (lensFacing == CameraSelector.LENS_FACING_BACK) {
                            CameraSelector.LENS_FACING_FRONT
                        } else {
                            CameraSelector.LENS_FACING_BACK
                        }
                    },
                    color = Color.White.copy(alpha = 0.14f),
                    shape = CircleShape,
                    modifier = Modifier
                        .size(52.dp)
                        .testTag("camera_switch_button"),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Rounded.Cameraswitch,
                            contentDescription = stringResource(R.string.camera_switch),
                            tint = CameraInk,
                            modifier = Modifier.size(22.dp),
                        )
                    }
                }
            }
        }

        // Shutter flash overlay
        if (flashOverlayAlpha.value > 0.01f) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.White.copy(alpha = flashOverlayAlpha.value)),
            )
        }
    }

    if (showAlbumSheet) {
        AlbumPickerSheet(
            title = "Save captures to album",
            albums = albums,
            selectedAlbumId = selectedAlbumId,
            onSelectAlbum = onSelectAlbum,
            onCreateNew = { showCreateAlbumDialog = true },
            onDismiss = { showAlbumSheet = false },
        )
    }

    if (showCreateAlbumDialog) {
        TextInputDialog(
            title = stringResource(R.string.albums_create_title),
            placeholder = stringResource(R.string.albums_name_hint),
            confirmLabel = stringResource(R.string.action_create),
            onDismiss = { showCreateAlbumDialog = false },
            onConfirm = { name ->
                onCreateAlbum(name) { newId -> onSelectAlbum(newId) }
                showCreateAlbumDialog = false
            },
        )
    }
}

@Composable
private fun CameraPermissionScreen(
    onRequestPermission: () -> Unit,
    onPickFromGallery: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
            .padding(horizontal = 32.dp),
    ) {
        Surface(
            color = MaterialTheme.colorScheme.primaryContainer,
            shape = CircleShape,
            modifier = Modifier.size(80.dp),
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = Icons.Rounded.CameraAlt,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.size(36.dp),
                )
            }
        }
        Spacer(modifier = Modifier.height(22.dp))
        Text(
            text = stringResource(R.string.camera_permission_title),
            style = MaterialTheme.typography.headlineMedium,
            color = MaterialTheme.colorScheme.onBackground,
            textAlign = TextAlign.Center,
        )
        Spacer(modifier = Modifier.height(10.dp))
        Text(
            text = stringResource(R.string.camera_permission_body),
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        Spacer(modifier = Modifier.height(26.dp))
        Button(
            onClick = onRequestPermission,
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier
                .fillMaxWidth()
                .height(52.dp)
                .testTag("camera_grant_permission_button"),
        ) {
            Text(stringResource(R.string.camera_permission_grant))
        }
        Spacer(modifier = Modifier.height(10.dp))
        androidx.compose.material3.OutlinedButton(
            onClick = onPickFromGallery,
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier
                .fillMaxWidth()
                .height(52.dp)
                .testTag("camera_denied_gallery_button"),
        ) {
            Icon(Icons.Rounded.PhotoLibrary, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(8.dp))
            Text(stringResource(R.string.feed_pick_photos))
        }
    }
}
