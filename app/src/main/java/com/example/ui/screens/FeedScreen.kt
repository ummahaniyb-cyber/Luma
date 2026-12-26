package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroidSize
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.pager.VerticalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Compare
import androidx.compose.material.icons.rounded.CreateNewFolder
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.PhotoFilter
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.data.local.PhotoEntity
import com.example.data.repository.ImportProgress
import com.example.data.repository.LumaRepository
import com.example.media.MediaAccessState
import com.example.model.BuiltInFilters
import com.example.model.FilterParams
import com.example.model.FilterPreset
import com.example.ui.components.FilterPresetStrip
import com.example.ui.components.FilterSliderRow
import com.example.ui.components.FilteredImageSurface
import com.example.ui.components.OfflineBadge
import com.example.ui.components.TextInputDialog
import com.example.ui.components.photoModelOrSample
import com.example.ui.state.FeedScope
import com.example.ui.theme.CameraCanvas
import com.example.ui.theme.CameraInk
import kotlinx.coroutines.launch
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FeedScreen(
    photos: List<PhotoEntity>,
    scope: FeedScope,
    startPhotoId: String?,
    presets: List<FilterPreset>,
    showGestureHint: Boolean,
    isImporting: Boolean,
    importProgress: ImportProgress?,
    isPreparingShare: Boolean,
    mediaAccessState: MediaAccessState,
    onRequestMediaPermission: () -> Unit,
    onScanPhonePhotos: () -> Unit,
    onConsumeStartPhotoId: () -> Unit,
    onDismissHint: () -> Unit,
    onScopeChange: (FeedScope) -> Unit,
    onToggleFavorite: (PhotoEntity) -> Unit,
    onApplyPreset: (PhotoEntity, FilterPreset, Float) -> Unit,
    onUpdateCustomParams: (String, String, Float, FilterParams) -> Unit,
    onSaveCustomPreset: (String, FilterParams) -> Unit,
    onSharePhoto: (PhotoEntity) -> Unit,
    onExportPhoto: (PhotoEntity) -> Unit,
    onDeletePhoto: (PhotoEntity) -> Unit,
    onImportFolder: () -> Unit,
    onPickPhotos: () -> Unit,
    onOpenCamera: () -> Unit,
    modifier: Modifier = Modifier,
) {
    if (photos.isEmpty()) {
        FeedEmptyState(
            scope = scope,
            isImporting = isImporting,
            importProgress = importProgress,
            mediaAccessState = mediaAccessState,
            onRequestMediaPermission = onRequestMediaPermission,
            onScanPhonePhotos = onScanPhonePhotos,
            onClearScope = { onScopeChange(FeedScope.All) },
            onImportFolder = onImportFolder,
            onPickPhotos = onPickPhotos,
            onOpenCamera = onOpenCamera,
            modifier = modifier,
        )
        return
    }

    val haptic = LocalHapticFeedback.current
    val coroutineScope = rememberCoroutineScope()

    val initialIndex = remember(startPhotoId, photos.size) {
        if (startPhotoId != null) {
            photos.indexOfFirst { it.id == startPhotoId }.coerceAtLeast(0)
        } else {
            0
        }
    }

    val pagerState = rememberPagerState(initialPage = initialIndex, pageCount = { photos.size })

    LaunchedEffect(startPhotoId, photos) {
        if (startPhotoId != null) {
            val idx = photos.indexOfFirst { it.id == startPhotoId }
            if (idx >= 0) {
                pagerState.scrollToPage(idx)
            }
            onConsumeStartPhotoId()
        }
    }

    var controlsVisible by remember { mutableStateOf(true) }
    var filterDrawerOpen by remember { mutableStateOf(false) }
    var showFineTune by remember { mutableStateOf(false) }
    var showSavePresetDialog by remember { mutableStateOf(false) }
    var showPhotoInfoSheet by remember { mutableStateOf(false) }
    var photoPendingDelete by remember { mutableStateOf<PhotoEntity?>(null) }

    val safeIndex = pagerState.currentPage.coerceIn(0, photos.lastIndex)
    val currentPhoto = photos[safeIndex]

    val compareInteraction = remember { MutableInteractionSource() }
    val comparingOriginal by compareInteraction.collectIsPressedAsState()

    val heartScale = remember { Animatable(0f) }
    var showHeartBurst by remember { mutableStateOf(false) }

    // Dismiss filter sheet cleanly on system/gesture back
    BackHandler(enabled = filterDrawerOpen) {
        filterDrawerOpen = false
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(CameraCanvas),
    ) {
        VerticalPager(
            state = pagerState,
            beyondViewportPageCount = 1,
            modifier = Modifier
                .fillMaxSize()
                .testTag("vertical_photo_pager"),
        ) { page ->
            val photo = photos[page]
            val isCurrent = page == safeIndex
            val effectiveParams = if (isCurrent && comparingOriginal) {
                FilterParams()
            } else {
                photo.toFilterParams().scaled(photo.filterIntensity)
            }

            var scale by remember(photo.id) { mutableFloatStateOf(1f) }
            var offset by remember(photo.id) { mutableStateOf(Offset.Zero) }

            val pageOffset = ((pagerState.currentPage - page) + pagerState.currentPageOffsetFraction)
            val parallaxScale = (1f - (abs(pageOffset) * 0.08f)).coerceIn(0.9f, 1f)
            val parallaxAlpha = (1f - (abs(pageOffset) * 0.35f)).coerceIn(0.45f, 1f)

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        scaleX = parallaxScale
                        scaleY = parallaxScale
                        alpha = parallaxAlpha
                    }
                    .pointerInput(photo.id) {
                        detectTapGestures(
                            onTap = {
                                if (filterDrawerOpen) {
                                    filterDrawerOpen = false
                                } else {
                                    controlsVisible = !controlsVisible
                                }
                                if (showGestureHint) onDismissHint()
                            },
                            onDoubleTap = {
                                if (scale > 1.05f) {
                                    scale = 1f
                                    offset = Offset.Zero
                                } else {
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                    onToggleFavorite(photo)
                                    showHeartBurst = true
                                    coroutineScope.launch {
                                        heartScale.snapTo(0.4f)
                                        heartScale.animateTo(
                                            targetValue = 1.25f,
                                            animationSpec = spring(
                                                dampingRatio = Spring.DampingRatioMediumBouncy,
                                                stiffness = Spring.StiffnessMedium,
                                            ),
                                        )
                                        heartScale.animateTo(0f, spring(stiffness = Spring.StiffnessLow))
                                        showHeartBurst = false
                                    }
                                }
                            },
                        )
                    }
                    .pointerInput(photo.id) {
                        // Two-finger pinch-to-zoom that never hijacks single-finger vertical swipes
                        awaitEachGesture {
                            awaitFirstDown(requireUnconsumed = false)
                            do {
                                val event = awaitPointerEvent()
                                val zoomChange = event.calculateZoom()
                                val panChange = event.calculatePan()
                                val centroidSize = event.calculateCentroidSize(useCurrent = false)
                                val isPinching = event.changes.size >= 2 || (scale > 1.02f && centroidSize >= 0f)
                                if (isPinching && (zoomChange != 1f || scale > 1.02f)) {
                                    val newScale = (scale * zoomChange).coerceIn(1f, 3.8f)
                                    scale = newScale
                                    if (newScale > 1.02f) {
                                        val maxPanX = (size.width * (newScale - 1f)) / 2f
                                        val maxPanY = (size.height * (newScale - 1f)) / 2f
                                        offset = Offset(
                                            x = (offset.x + panChange.x).coerceIn(-maxPanX, maxPanX),
                                            y = (offset.y + panChange.y).coerceIn(-maxPanY, maxPanY),
                                        )
                                        event.changes.forEach { if (it.positionChanged()) it.consume() }
                                    } else {
                                        offset = Offset.Zero
                                    }
                                }
                            } while (event.changes.any { it.pressed })
                        }
                    },
                contentAlignment = Alignment.Center,
            ) {
                FilteredImageSurface(
                    model = photoModelOrSample(photo.localPath),
                    params = effectiveParams,
                    contentDescription = photo.displayName,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            scaleX = scale
                            scaleY = scale
                            translationX = offset.x
                            translationY = offset.y
                        },
                )
            }
        }

        // Animated double-tap heart burst
        if (showHeartBurst) {
            Icon(
                imageVector = Icons.Rounded.Favorite,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier
                    .align(Alignment.Center)
                    .size(96.dp)
                    .graphicsLayer {
                        scaleX = heartScale.value
                        scaleY = heartScale.value
                        alpha = heartScale.value.coerceIn(0f, 1f)
                    },
            )
        }

        // Subtle original compare badge
        AnimatedVisibility(
            visible = comparingOriginal,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier
                .align(Alignment.TopCenter)
                .statusBarsPadding()
                .padding(top = 68.dp),
        ) {
            Surface(
                color = Color.Black.copy(alpha = 0.72f),
                shape = RoundedCornerShape(999.dp),
            ) {
                Text(
                    text = "ORIGINAL",
                    style = MaterialTheme.typography.labelMedium,
                    color = CameraInk,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                )
            }
        }

        // Top editorial gradient + scope pills
        AnimatedVisibility(
            visible = controlsVisible,
            enter = fadeIn() + slideInVertically { -it / 2 },
            exit = fadeOut() + slideOutVertically { -it / 2 },
            modifier = Modifier.align(Alignment.TopCenter),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(Color.Black.copy(alpha = 0.72f), Color.Transparent),
                        )
                    )
                    .statusBarsPadding()
                    .padding(horizontal = 12.dp, vertical = 8.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    if (scope is FeedScope.Album) {
                        IconButton(
                            onClick = { onScopeChange(FeedScope.All) },
                            modifier = Modifier.testTag("feed_scope_back_button"),
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                contentDescription = stringResource(R.string.action_back),
                                tint = CameraInk,
                            )
                        }
                        Text(
                            text = scope.albumName,
                            style = MaterialTheme.typography.titleMedium,
                            color = CameraInk,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                    } else {
                        FilterChip(
                            selected = scope is FeedScope.All,
                            onClick = { onScopeChange(FeedScope.All) },
                            label = { Text(stringResource(R.string.feed_all_photos)) },
                            colors = FilterChipDefaults.filterChipColors(
                                containerColor = Color.Black.copy(alpha = 0.42f),
                                labelColor = CameraInk.copy(alpha = 0.85f),
                                selectedContainerColor = MaterialTheme.colorScheme.primary,
                                selectedLabelColor = MaterialTheme.colorScheme.onPrimary,
                            ),
                            border = null,
                            modifier = Modifier.testTag("feed_chip_all"),
                        )
                        FilterChip(
                            selected = scope is FeedScope.Favorites,
                            onClick = { onScopeChange(FeedScope.Favorites) },
                            label = { Text(stringResource(R.string.feed_favorites)) },
                            colors = FilterChipDefaults.filterChipColors(
                                containerColor = Color.Black.copy(alpha = 0.42f),
                                labelColor = CameraInk.copy(alpha = 0.85f),
                                selectedContainerColor = MaterialTheme.colorScheme.primary,
                                selectedLabelColor = MaterialTheme.colorScheme.onPrimary,
                            ),
                            border = null,
                            modifier = Modifier.testTag("feed_chip_favorites"),
                        )
                        Spacer(modifier = Modifier.weight(1f))
                    }

                    OfflineBadge(onDarkOverlay = true)
                    Surface(
                        color = Color.Black.copy(alpha = 0.48f),
                        shape = RoundedCornerShape(999.dp),
                    ) {
                        Text(
                            text = String.format(Locale.US, "%02d/%02d", safeIndex + 1, photos.size),
                            style = MaterialTheme.typography.labelSmall,
                            color = CameraInk,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                        )
                    }
                }
            }
        }

        // Right-side thumb-friendly vertical action rail
        AnimatedVisibility(
            visible = controlsVisible && !filterDrawerOpen,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(end = 10.dp, bottom = 104.dp),
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                OverlayActionButton(
                    icon = if (currentPhoto.isFavorite) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                    label = stringResource(R.string.action_favorite),
                    tint = if (currentPhoto.isFavorite) MaterialTheme.colorScheme.primary else CameraInk,
                    testTag = "feed_favorite_button",
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onToggleFavorite(currentPhoto)
                    },
                )
                OverlayActionButton(
                    icon = Icons.Rounded.PhotoFilter,
                    label = stringResource(R.string.action_filter),
                    tint = if (!currentPhoto.toFilterParams().isIdentity) MaterialTheme.colorScheme.secondary else CameraInk,
                    testTag = "feed_filter_button",
                    onClick = { filterDrawerOpen = true },
                )
                // Press & hold to compare original
                Surface(
                    onClick = {},
                    interactionSource = compareInteraction,
                    color = Color.Black.copy(alpha = 0.48f),
                    shape = CircleShape,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("feed_compare_button"),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Rounded.Compare,
                            contentDescription = stringResource(R.string.cd_compare_original),
                            tint = CameraInk,
                            modifier = Modifier.size(22.dp),
                        )
                    }
                }
                OverlayActionButton(
                    icon = Icons.Rounded.Share,
                    label = stringResource(R.string.action_share),
                    tint = CameraInk,
                    testTag = "feed_share_button",
                    onClick = { onSharePhoto(currentPhoto) },
                )
                OverlayActionButton(
                    icon = Icons.Rounded.Download,
                    label = stringResource(R.string.action_export_gallery),
                    tint = CameraInk,
                    testTag = "feed_export_button",
                    onClick = { onExportPhoto(currentPhoto) },
                )
                OverlayActionButton(
                    icon = Icons.Rounded.Info,
                    label = "Photo details",
                    tint = CameraInk.copy(alpha = 0.9f),
                    testTag = "feed_info_button",
                    onClick = { showPhotoInfoSheet = true },
                )
                OverlayActionButton(
                    icon = Icons.Rounded.DeleteOutline,
                    label = stringResource(R.string.action_delete),
                    tint = CameraInk.copy(alpha = 0.85f),
                    testTag = "feed_delete_button",
                    onClick = { photoPendingDelete = currentPhoto },
                )
            }
        }

        // Bottom caption metadata strip
        AnimatedVisibility(
            visible = controlsVisible && !filterDrawerOpen,
            enter = fadeIn() + slideInVertically { it / 2 },
            exit = fadeOut() + slideOutVertically { it / 2 },
            modifier = Modifier.align(Alignment.BottomStart),
        ) {
            val activePresetName = presets.firstOrNull { it.id == currentPhoto.filterPresetId }?.name
                ?: BuiltInFilters.ORIGINAL.name
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(Color.Transparent, Color.Black.copy(alpha = 0.78f)),
                        )
                    )
                    .padding(start = 16.dp, end = 76.dp, top = 28.dp, bottom = 18.dp),
            ) {
                Text(
                    text = currentPhoto.displayName.substringBeforeLast('.'),
                    style = MaterialTheme.typography.titleMedium,
                    color = CameraInk,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(modifier = Modifier.height(3.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = "${currentPhoto.width}×${currentPhoto.height}",
                        style = MaterialTheme.typography.labelSmall,
                        color = CameraInk.copy(alpha = 0.72f),
                    )
                    Text(
                        text = "·",
                        color = CameraInk.copy(alpha = 0.5f),
                    )
                    Text(
                        text = activePresetName,
                        style = MaterialTheme.typography.labelSmall,
                        color = if (activePresetName != BuiltInFilters.ORIGINAL.name) {
                            MaterialTheme.colorScheme.secondary
                        } else {
                            CameraInk.copy(alpha = 0.72f)
                        },
                    )
                }
                if (showGestureHint) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = stringResource(R.string.feed_swipe_hint),
                        style = MaterialTheme.typography.bodySmall,
                        color = CameraInk.copy(alpha = 0.6f),
                    )
                }
            }
        }

        // Slide-up live filter editor panel
        AnimatedVisibility(
            visible = filterDrawerOpen,
            enter = slideInVertically { it } + fadeIn(),
            exit = slideOutVertically { it } + fadeOut(),
            modifier = Modifier.align(Alignment.BottomCenter),
        ) {
            Surface(
                color = Color(0xEB101016),
                shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding(),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 12.dp, bottom = 18.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp),
                    ) {
                        Text(
                            text = if (showFineTune) "Adjust" else stringResource(R.string.nav_filters),
                            style = MaterialTheme.typography.headlineSmall,
                            color = CameraInk,
                            modifier = Modifier.weight(1f),
                        )
                        IconButton(
                            onClick = { showFineTune = !showFineTune },
                            modifier = Modifier.testTag("feed_finetune_toggle"),
                        ) {
                            Icon(
                                imageVector = if (showFineTune) Icons.Rounded.PhotoFilter else Icons.Rounded.Tune,
                                contentDescription = "Toggle fine-tune sliders",
                                tint = if (showFineTune) MaterialTheme.colorScheme.primary else CameraInk,
                            )
                        }
                        if (showFineTune) {
                            TextButton(
                                onClick = { showSavePresetDialog = true },
                                modifier = Modifier.testTag("feed_save_preset_button"),
                            ) {
                                Text(stringResource(R.string.action_save), color = MaterialTheme.colorScheme.secondary)
                            }
                        }
                        IconButton(
                            onClick = { filterDrawerOpen = false },
                            modifier = Modifier.testTag("feed_close_filter_drawer"),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = stringResource(R.string.action_close),
                                tint = CameraInk,
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(6.dp))

                    if (!showFineTune) {
                        FilterPresetStrip(
                            presets = presets,
                            selectedPresetId = currentPhoto.filterPresetId,
                            previewModel = photoModelOrSample(currentPhoto.preferredThumbPath),
                            onDarkOverlay = true,
                            onSelect = { preset ->
                                onApplyPreset(currentPhoto, preset, currentPhoto.filterIntensity.takeIf { it > 0.05f } ?: 1f)
                            },
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        if (currentPhoto.filterPresetId != BuiltInFilters.ORIGINAL.id) {
                            FilterSliderRow(
                                label = stringResource(R.string.filters_intensity),
                                value = currentPhoto.filterIntensity,
                                valueRange = 0f..1f,
                                onDarkOverlay = true,
                                modifier = Modifier.padding(horizontal = 16.dp),
                                onValueChange = { intensity ->
                                    onUpdateCustomParams(
                                        currentPhoto.id,
                                        currentPhoto.filterPresetId,
                                        intensity,
                                        currentPhoto.toFilterParams(),
                                    )
                                },
                                testTag = "feed_intensity_slider",
                            )
                        }
                    } else {
                        val params = currentPhoto.toFilterParams()
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(220.dp)
                                .verticalScroll(rememberScrollState())
                                .padding(horizontal = 16.dp),
                        ) {
                            FilterSliderRow(
                                label = stringResource(R.string.filters_brightness),
                                value = params.exposure,
                                valueRange = -1f..1f,
                                onDarkOverlay = true,
                                onValueChange = {
                                    onUpdateCustomParams(currentPhoto.id, currentPhoto.filterPresetId, 1f, params.copy(exposure = it))
                                },
                            )
                            FilterSliderRow(
                                label = stringResource(R.string.filters_contrast),
                                value = params.contrast,
                                valueRange = -1f..1f,
                                onDarkOverlay = true,
                                onValueChange = {
                                    onUpdateCustomParams(currentPhoto.id, currentPhoto.filterPresetId, 1f, params.copy(contrast = it))
                                },
                            )
                            FilterSliderRow(
                                label = stringResource(R.string.filters_saturation),
                                value = params.saturation,
                                valueRange = -1f..1f,
                                onDarkOverlay = true,
                                onValueChange = {
                                    onUpdateCustomParams(currentPhoto.id, currentPhoto.filterPresetId, 1f, params.copy(saturation = it))
                                },
                            )
                            FilterSliderRow(
                                label = stringResource(R.string.filters_warmth),
                                value = params.warmth,
                                valueRange = -1f..1f,
                                onDarkOverlay = true,
                                accentColor = MaterialTheme.colorScheme.tertiary,
                                onValueChange = {
                                    onUpdateCustomParams(currentPhoto.id, currentPhoto.filterPresetId, 1f, params.copy(warmth = it))
                                },
                            )
                            FilterSliderRow(
                                label = stringResource(R.string.filters_tint),
                                value = params.tint,
                                valueRange = -1f..1f,
                                onDarkOverlay = true,
                                accentColor = MaterialTheme.colorScheme.secondary,
                                onValueChange = {
                                    onUpdateCustomParams(currentPhoto.id, currentPhoto.filterPresetId, 1f, params.copy(tint = it))
                                },
                            )
                            FilterSliderRow(
                                label = stringResource(R.string.filters_fade),
                                value = params.fade,
                                valueRange = 0f..1f,
                                onDarkOverlay = true,
                                onValueChange = {
                                    onUpdateCustomParams(currentPhoto.id, currentPhoto.filterPresetId, 1f, params.copy(fade = it))
                                },
                            )
                            FilterSliderRow(
                                label = stringResource(R.string.filters_vignette),
                                value = params.vignette,
                                valueRange = 0f..1f,
                                onDarkOverlay = true,
                                onValueChange = {
                                    onUpdateCustomParams(currentPhoto.id, currentPhoto.filterPresetId, 1f, params.copy(vignette = it))
                                },
                            )
                        }
                    }
                }
            }
        }

        // Preparing share overlay
        if (isPreparingShare) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.55f)),
                contentAlignment = Alignment.Center,
            ) {
                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    shape = RoundedCornerShape(20.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                        modifier = Modifier.padding(horizontal = 24.dp, vertical = 18.dp),
                    ) {
                        CircularProgressIndicator(modifier = Modifier.size(22.dp), strokeWidth = 2.5.dp)
                        Text(
                            text = stringResource(R.string.share_preparing),
                            style = MaterialTheme.typography.titleSmall,
                        )
                    }
                }
            }
        }
    }

    if (showSavePresetDialog) {
        TextInputDialog(
            title = stringResource(R.string.filters_save_preset),
            placeholder = stringResource(R.string.filters_preset_name),
            confirmLabel = stringResource(R.string.action_save),
            onDismiss = { showSavePresetDialog = false },
            onConfirm = { name ->
                onSaveCustomPreset(name, currentPhoto.toFilterParams().scaled(currentPhoto.filterIntensity))
                showSavePresetDialog = false
            },
        )
    }

    if (showPhotoInfoSheet) {
        val dateText = remember(currentPhoto.capturedAt) {
            SimpleDateFormat("MMM d, yyyy · HH:mm", Locale.getDefault()).format(Date(currentPhoto.capturedAt))
        }
        val activePresetName = presets.firstOrNull { it.id == currentPhoto.filterPresetId }?.name
            ?: BuiltInFilters.ORIGINAL.name
        val isLiveDeviceUri = currentPhoto.localPath.startsWith("content://")
        val hasLocalFile = remember(currentPhoto.localPath) { !isLiveDeviceUri && File(currentPhoto.localPath).exists() }
        val hasThumbFile = remember(currentPhoto.thumbnailPath) {
            !currentPhoto.thumbnailPath.isNullOrBlank() && File(currentPhoto.thumbnailPath).exists()
        }
        ModalBottomSheet(
            onDismissRequest = { showPhotoInfoSheet = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = MaterialTheme.colorScheme.surfaceContainer,
        ) {
            Column(
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 28.dp),
            ) {
                Text(
                    text = "Media Details",
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                DetailRow("Filename", currentPhoto.displayName)
                DetailRow("Resolution", "${currentPhoto.width} × ${currentPhoto.height} px")
                DetailRow("File size", LumaRepository.formatBytes(currentPhoto.fileSizeBytes))
                DetailRow("Format", currentPhoto.mimeType)
                DetailRow("Date", dateText)
                DetailRow("Active filter", activePresetName)
                DetailRow(
                    "Storage",
                    when {
                        isLiveDeviceUri -> "On device (live)"
                        hasLocalFile -> "Cached offline"
                        else -> "Missing"
                    },
                )
                DetailRow("Thumbnail cache", if (hasThumbFile) "Indexed" else if (isLiveDeviceUri) "On demand" else "Pending")
                if (currentPhoto.contentHash.isNotBlank()) {
                    DetailRow("Fingerprint", currentPhoto.contentHash.take(16))
                }
            }
        }
    }

    photoPendingDelete?.let { target ->
        AlertDialog(
            onDismissRequest = { photoPendingDelete = null },
            title = { Text("Remove photo?") },
            text = { Text("This deletes the offline copy from Luma. The original file on your phone stays safe.") },
            confirmButton = {
                TextButton(
                    onClick = {
                        onDeletePhoto(target)
                        photoPendingDelete = null
                    },
                    modifier = Modifier.testTag("confirm_delete_photo"),
                ) {
                    Text(stringResource(R.string.action_delete), color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { photoPendingDelete = null }) {
                    Text(stringResource(R.string.action_cancel))
                }
            },
        )
    }
}

@Composable
private fun OverlayActionButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    tint: Color,
    testTag: String,
    onClick: () -> Unit,
) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Surface(
            onClick = onClick,
            color = Color.Black.copy(alpha = 0.48f),
            shape = CircleShape,
            modifier = Modifier
                .size(48.dp)
                .testTag(testTag),
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = icon,
                    contentDescription = label,
                    tint = tint,
                    modifier = Modifier.size(22.dp),
                )
            }
        }
    }
}

@Composable
private fun FeedEmptyState(
    scope: FeedScope,
    isImporting: Boolean,
    importProgress: ImportProgress?,
    mediaAccessState: MediaAccessState,
    onRequestMediaPermission: () -> Unit,
    onScanPhonePhotos: () -> Unit,
    onClearScope: () -> Unit,
    onImportFolder: () -> Unit,
    onPickPhotos: () -> Unit,
    onOpenCamera: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val previewPainter = if (LocalInspectionMode.current) {
        painterResource(R.drawable.img_empty_albums)
    } else null

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 28.dp, vertical = 24.dp),
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.widthIn(max = 460.dp),
        ) {
            AsyncImage(
                model = R.drawable.img_empty_albums,
                contentDescription = stringResource(R.string.cd_empty_illustration),
                placeholder = previewPainter,
                error = previewPainter,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(4f / 3f)
                    .clip(RoundedCornerShape(24.dp)),
            )
            Spacer(modifier = Modifier.height(24.dp))
            if (isImporting) {
                Surface(
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text(
                            text = if (importProgress != null) {
                                "Importing ${importProgress.albumName} · ${importProgress.current}/${importProgress.total}"
                            } else {
                                stringResource(R.string.albums_importing)
                            },
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        if (importProgress != null && importProgress.total > 0) {
                            LinearProgressIndicator(
                                progress = { importProgress.fraction },
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.fillMaxWidth(),
                            )
                        } else {
                            LinearProgressIndicator(
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                    }
                }
                Spacer(modifier = Modifier.height(16.dp))
            }
            Text(
                text = if (scope is FeedScope.Favorites) {
                    "No favorites yet"
                } else {
                    stringResource(R.string.feed_empty_title)
                },
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.onBackground,
                textAlign = TextAlign.Center,
            )
            Spacer(modifier = Modifier.height(10.dp))
            Text(
                text = if (scope is FeedScope.Favorites) {
                    "Double-tap any photo in your vertical reel to pin it here for quick viewing."
                } else {
                    stringResource(R.string.feed_empty_subtitle)
                },
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
            Spacer(modifier = Modifier.height(24.dp))

            if (scope is FeedScope.Favorites) {
                Button(
                    onClick = onClearScope,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp)
                        .testTag("empty_back_to_all"),
                    shape = RoundedCornerShape(16.dp),
                ) {
                    Text(stringResource(R.string.feed_all_photos))
                }
            } else {
                if (mediaAccessState != MediaAccessState.FULL) {
                    Button(
                        onClick = onRequestMediaPermission,
                        enabled = !isImporting,
                        shape = RoundedCornerShape(16.dp),
                        contentPadding = PaddingValues(vertical = 14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("feed_empty_allow_media"),
                    ) {
                        Icon(Icons.Rounded.PhotoLibrary, contentDescription = null, modifier = Modifier.size(20.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            if (mediaAccessState == MediaAccessState.PARTIAL) {
                                "Allow All Phone Photos"
                            } else {
                                "Allow Photo Access"
                            }
                        )
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                } else {
                    Button(
                        onClick = onScanPhonePhotos,
                        enabled = !isImporting,
                        shape = RoundedCornerShape(16.dp),
                        contentPadding = PaddingValues(vertical = 14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("feed_empty_scan_photos"),
                    ) {
                        Icon(Icons.Rounded.PhotoLibrary, contentDescription = null, modifier = Modifier.size(20.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Scan Phone Photos")
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                }
                FilledTonalButton(
                    onClick = onPickPhotos,
                    enabled = !isImporting,
                    shape = RoundedCornerShape(16.dp),
                    contentPadding = PaddingValues(vertical = 14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("feed_empty_pick_photos"),
                ) {
                    Icon(Icons.Rounded.PhotoLibrary, contentDescription = null, modifier = Modifier.size(20.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(stringResource(R.string.feed_pick_photos))
                }
                Spacer(modifier = Modifier.height(10.dp))
                FilledTonalButton(
                    onClick = onImportFolder,
                    enabled = !isImporting,
                    shape = RoundedCornerShape(16.dp),
                    contentPadding = PaddingValues(vertical = 14.dp),
                    colors = ButtonDefaults.filledTonalButtonColors(
                        containerColor = MaterialTheme.colorScheme.secondaryContainer,
                        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("feed_empty_import_folder"),
                ) {
                    Icon(Icons.Rounded.CreateNewFolder, contentDescription = null, modifier = Modifier.size(20.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(stringResource(R.string.feed_import_folder))
                }
                Spacer(modifier = Modifier.height(10.dp))
                OutlinedButton(
                    onClick = onOpenCamera,
                    enabled = !isImporting,
                    shape = RoundedCornerShape(16.dp),
                    contentPadding = PaddingValues(vertical = 14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("feed_empty_open_camera"),
                ) {
                    Icon(Icons.Rounded.CameraAlt, contentDescription = null, modifier = Modifier.size(20.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(stringResource(R.string.feed_open_camera))
                }
            }
        }
    }
}

@Composable
private fun DetailRow(label: String, value: String) {
    Row(
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(modifier = Modifier.width(12.dp))
        Text(
            text = value,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

