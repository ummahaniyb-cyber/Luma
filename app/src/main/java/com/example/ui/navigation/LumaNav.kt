package com.example.ui.navigation

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.CameraAlt
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.ViewCarousel
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.ViewCarousel
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.example.R
import com.example.media.MediaAccessState
import com.example.media.MediaStoreScanner
import com.example.ui.screens.AlbumDetailScreen
import com.example.ui.screens.AlbumsScreen
import com.example.ui.screens.CameraScreen
import com.example.ui.screens.FeedScreen
import com.example.ui.screens.FilterLabScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.state.FeedScope
import com.example.ui.state.LumaViewModel
import com.example.ui.state.UiEvent
import com.example.ui.theme.CameraCanvas
import com.example.ui.theme.CameraInk

object LumaRoutes {
    const val FEED = "feed"
    const val ALBUMS = "albums"
    const val ALBUM_DETAIL = "album_detail/{albumId}"
    const val CAMERA = "camera"
    const val FILTERS = "filters"
    const val SETTINGS = "settings"

    fun albumDetail(albumId: String): String = "album_detail/$albumId"
}

private data class NavTab(
    val route: String,
    val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String,
)

private val MAIN_TABS = listOf(
    NavTab(LumaRoutes.FEED, R.string.nav_feed, Icons.Rounded.ViewCarousel, Icons.Outlined.ViewCarousel, "nav_tab_feed"),
    NavTab(LumaRoutes.ALBUMS, R.string.nav_albums, Icons.Rounded.PhotoLibrary, Icons.Outlined.PhotoLibrary, "nav_tab_albums"),
    NavTab(LumaRoutes.CAMERA, R.string.nav_camera, Icons.Rounded.CameraAlt, Icons.Outlined.CameraAlt, "nav_tab_camera"),
    NavTab(LumaRoutes.FILTERS, R.string.nav_filters, Icons.Rounded.AutoAwesome, Icons.Outlined.AutoAwesome, "nav_tab_filters"),
    NavTab(LumaRoutes.SETTINGS, R.string.nav_settings, Icons.Rounded.Settings, Icons.Outlined.Settings, "nav_tab_settings"),
)

@Composable
fun LumaAppShell(viewModel: LumaViewModel) {
    val context = LocalContext.current
    val navController = rememberNavController()
    val snackbarHostState = remember { SnackbarHostState() }

    val albums by viewModel.albums.collectAsStateWithLifecycle()
    val allPhotos by viewModel.allPhotos.collectAsStateWithLifecycle()
    val presets by viewModel.filterPresets.collectAsStateWithLifecycle()
    val themeMode by viewModel.themeMode.collectAsStateWithLifecycle()
    val totalOfflineBytes by viewModel.totalOfflineBytes.collectAsStateWithLifecycle()
    val thumbCacheBytes by viewModel.thumbCacheBytes.collectAsStateWithLifecycle()
    val shareCacheBytes by viewModel.shareCacheBytes.collectAsStateWithLifecycle()
    val showGestureHint by viewModel.showGestureHint.collectAsStateWithLifecycle()
    val lastCameraFilterId by viewModel.lastCameraFilterId.collectAsStateWithLifecycle()
    val lastCameraAlbumId by viewModel.lastCameraAlbumId.collectAsStateWithLifecycle()
    val feedScope by viewModel.feedScope.collectAsStateWithLifecycle()
    val feedStartPhotoId by viewModel.feedStartPhotoId.collectAsStateWithLifecycle()
    val isImporting by viewModel.isImporting.collectAsStateWithLifecycle()
    val importProgress by viewModel.importProgress.collectAsStateWithLifecycle()
    val isRepairingCache by viewModel.isRepairingCache.collectAsStateWithLifecycle()
    val isPreparingShare by viewModel.isPreparingShare.collectAsStateWithLifecycle()

    var pendingPickAlbumId by remember { mutableStateOf<String?>(null) }
    var mediaAccessState by remember { mutableStateOf(MediaStoreScanner.getMediaAccessState(context)) }

    val mediaPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions(),
    ) {
        val updated = MediaStoreScanner.getMediaAccessState(context)
        mediaAccessState = updated
        if (updated != MediaAccessState.NONE) {
            viewModel.syncDeviceGallery(silentIfNoNew = false)
        }
    }

    LaunchedEffect(Unit) {
        val current = MediaStoreScanner.getMediaAccessState(context)
        mediaAccessState = current
        if (current != MediaAccessState.NONE) {
            viewModel.syncDeviceGallery(silentIfNoNew = true)
        } else {
            mediaPermissionLauncher.launch(MediaStoreScanner.requiredPermissions())
        }
    }

    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        val updated = MediaStoreScanner.getMediaAccessState(context)
        if (updated != mediaAccessState) {
            mediaAccessState = updated
            if (updated != MediaAccessState.NONE) {
                viewModel.syncDeviceGallery(silentIfNoNew = true)
            }
        }
    }

    val folderPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree(),
    ) { uri ->
        if (uri != null) {
            viewModel.importFolderTree(uri)
        }
    }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia(),
    ) { uris ->
        if (uris.isNotEmpty()) {
            viewModel.importPhotoUris(
                uris = uris,
                targetAlbumId = pendingPickAlbumId,
                newAlbumName = if (pendingPickAlbumId == null) "Gallery Import" else null,
            )
        }
        pendingPickAlbumId = null
    }

    fun launchPickPhotos(targetAlbumId: String? = null) {
        pendingPickAlbumId = targetAlbumId
        photoPickerLauncher.launch(
            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
        )
    }

    fun navigateToTab(route: String) {
        navController.navigate(route) {
            popUpTo(navController.graph.findStartDestination().id) {
                saveState = true
            }
            launchSingleTop = true
            restoreState = true
        }
    }

    LaunchedEffect(Unit) {
        viewModel.refreshCacheMetrics(context)
        viewModel.events.collect { event ->
            when (event) {
                is UiEvent.ShowMessage -> snackbarHostState.showSnackbar(event.text)
                is UiEvent.LaunchShare -> {
                    try {
                        context.startActivity(event.intent)
                    } catch (_: Exception) {
                        snackbarHostState.showSnackbar("No app available to share this image")
                    }
                }
            }
        }
    }

    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route ?: LumaRoutes.FEED
    val isDarkChrome = currentRoute == LumaRoutes.CAMERA || (currentRoute == LumaRoutes.FEED && allPhotos.isNotEmpty())
    val showBottomChrome = !currentRoute.startsWith("album_detail")

    val feedPhotos = remember(allPhotos, feedScope) {
        when (val s = feedScope) {
            FeedScope.All -> allPhotos
            FeedScope.Favorites -> allPhotos.filter { it.isFavorite }
            is FeedScope.Album -> allPhotos.filter { it.albumId == s.albumId }
        }
    }

    val cacheClearedText = stringResource(R.string.settings_cache_cleared)

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 600.dp

        Scaffold(
            snackbarHost = { SnackbarHost(snackbarHostState) },
            contentWindowInsets = WindowInsets(0, 0, 0, 0),
            containerColor = MaterialTheme.colorScheme.background,
            bottomBar = {
                if (!useRail && showBottomChrome) {
                    NavigationBar(
                        windowInsets = WindowInsets.navigationBars,
                        containerColor = if (isDarkChrome) CameraCanvas else MaterialTheme.colorScheme.surfaceContainerLow,
                        contentColor = if (isDarkChrome) CameraInk else MaterialTheme.colorScheme.onSurface,
                        tonalElevation = if (isDarkChrome) 0.dp else 2.dp,
                    ) {
                        MAIN_TABS.forEach { tab ->
                            val selected = currentRoute == tab.route
                            NavigationBarItem(
                                selected = selected,
                                onClick = { navigateToTab(tab.route) },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = stringResource(tab.labelRes),
                                    )
                                },
                                label = { Text(stringResource(tab.labelRes), maxLines = 1) },
                                colors = if (isDarkChrome) {
                                    NavigationBarItemDefaults.colors(
                                        selectedIconColor = MaterialTheme.colorScheme.primary,
                                        selectedTextColor = MaterialTheme.colorScheme.primary,
                                        unselectedIconColor = Color.White.copy(alpha = 0.65f),
                                        unselectedTextColor = Color.White.copy(alpha = 0.65f),
                                        indicatorColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.16f),
                                    )
                                } else {
                                    NavigationBarItemDefaults.colors(
                                        selectedIconColor = MaterialTheme.colorScheme.primary,
                                        selectedTextColor = MaterialTheme.colorScheme.primary,
                                        indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                                    )
                                },
                                modifier = Modifier.testTag(tab.testTag),
                            )
                        }
                    }
                }
            },
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
            ) {
                if (useRail && showBottomChrome) {
                    NavigationRail(
                        containerColor = if (isDarkChrome) CameraCanvas else MaterialTheme.colorScheme.surfaceContainerLow,
                        modifier = Modifier.fillMaxHeight(),
                    ) {
                        MAIN_TABS.forEach { tab ->
                            val selected = currentRoute == tab.route
                            NavigationRailItem(
                                selected = selected,
                                onClick = { navigateToTab(tab.route) },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = stringResource(tab.labelRes),
                                    )
                                },
                                label = { Text(stringResource(tab.labelRes)) },
                                modifier = Modifier.testTag(tab.testTag),
                            )
                        }
                    }
                }

                NavHost(
                    navController = navController,
                    startDestination = LumaRoutes.FEED,
                    enterTransition = {
                        fadeIn(tween(240)) + slideIntoContainer(
                            AnimatedContentTransitionScope.SlideDirection.Start,
                            tween(260),
                        ) { it / 12 }
                    },
                    exitTransition = { fadeOut(tween(180)) },
                    popEnterTransition = {
                        fadeIn(tween(220)) + slideIntoContainer(
                            AnimatedContentTransitionScope.SlideDirection.End,
                            tween(240),
                        ) { it / 12 }
                    },
                    popExitTransition = {
                        fadeOut(tween(180)) + slideOutOfContainer(
                            AnimatedContentTransitionScope.SlideDirection.End,
                            tween(240),
                        ) { it / 10 }
                    },
                    modifier = Modifier.weight(1f).fillMaxHeight(),
                ) {
                    composable(LumaRoutes.FEED) {
                        FeedScreen(
                            photos = feedPhotos,
                            scope = feedScope,
                            startPhotoId = feedStartPhotoId,
                            presets = presets,
                            showGestureHint = showGestureHint,
                            isImporting = isImporting,
                            importProgress = importProgress,
                            isPreparingShare = isPreparingShare,
                            mediaAccessState = mediaAccessState,
                            onRequestMediaPermission = {
                                mediaPermissionLauncher.launch(MediaStoreScanner.requiredPermissions())
                            },
                            onScanPhonePhotos = { viewModel.syncDeviceGallery(silentIfNoNew = false) },
                            onConsumeStartPhotoId = viewModel::consumeStartPhotoId,
                            onDismissHint = viewModel::dismissGestureHint,
                            onScopeChange = { newScope -> viewModel.setFeedScope(newScope) },
                            onToggleFavorite = viewModel::toggleFavorite,
                            onApplyPreset = viewModel::applyFilterPresetToPhoto,
                            onUpdateCustomParams = viewModel::updatePhotoCustomParams,
                            onSaveCustomPreset = { name, params -> viewModel.saveCustomPreset(name, params) },
                            onSharePhoto = { photo -> viewModel.sharePhoto(context, photo) },
                            onExportPhoto = { photo -> viewModel.exportPhotoToGallery(context, photo) },
                            onDeletePhoto = viewModel::deletePhoto,
                            onImportFolder = { folderPickerLauncher.launch(null) },
                            onPickPhotos = { launchPickPhotos(null) },
                            onOpenCamera = { navigateToTab(LumaRoutes.CAMERA) },
                        )
                    }

                    composable(LumaRoutes.ALBUMS) {
                        AlbumsScreen(
                            albums = albums,
                            totalOfflineBytes = totalOfflineBytes,
                            isImporting = isImporting,
                            importProgress = importProgress,
                            mediaAccessState = mediaAccessState,
                            onRequestMediaPermission = {
                                mediaPermissionLauncher.launch(MediaStoreScanner.requiredPermissions())
                            },
                            onImportFolder = { folderPickerLauncher.launch(null) },
                            onPickPhotos = { launchPickPhotos(null) },
                            onSyncAll = viewModel::syncAllLinkedAlbums,
                            onSyncAlbum = viewModel::syncLinkedAlbum,
                            onCacheAlbumOffline = viewModel::cacheAlbumOffline,
                            onCreateAlbum = { name -> viewModel.createAlbum(name) },
                            onOpenAlbum = { album ->
                                navController.navigate(LumaRoutes.albumDetail(album.id))
                            },
                            onRenameAlbum = viewModel::renameAlbum,
                            onDeleteAlbum = viewModel::deleteAlbum,
                        )
                    }

                    composable(
                        route = LumaRoutes.ALBUM_DETAIL,
                        arguments = listOf(navArgument("albumId") { type = NavType.StringType }),
                    ) { entry ->
                        val albumId = entry.arguments?.getString("albumId") ?: return@composable
                        val album = albums.firstOrNull { it.id == albumId }
                        val albumPhotos = remember(allPhotos, albumId) {
                            allPhotos.filter { it.albumId == albumId }
                        }
                        AlbumDetailScreen(
                            albumName = album?.name ?: "Album",
                            isLinkedFolder = !album?.sourceTreeUri.isNullOrBlank(),
                            totalBytes = album?.totalBytes ?: 0L,
                            photos = albumPhotos,
                            onBack = { navController.popBackStack() },
                            onSyncFolder = { viewModel.syncLinkedAlbum(albumId) },
                            onCacheOffline = { viewModel.cacheAlbumOffline(albumId) },
                            onAddPhotos = { launchPickPhotos(albumId) },
                            onOpenReel = { startId ->
                                viewModel.setFeedScope(
                                    FeedScope.Album(albumId, album?.name ?: "Album"),
                                    startPhotoId = startId,
                                )
                                navigateToTab(LumaRoutes.FEED)
                            },
                        )
                    }

                    composable(LumaRoutes.CAMERA) {
                        CameraScreen(
                            presets = presets,
                            selectedFilterId = lastCameraFilterId,
                            albums = albums,
                            selectedAlbumId = lastCameraAlbumId,
                            samplePreviewPath = allPhotos.firstOrNull()?.preferredThumbPath,
                            onSelectFilter = { preset -> viewModel.setLastCameraFilter(preset.id) },
                            onSelectAlbum = { albumId -> viewModel.setLastCameraAlbum(albumId) },
                            onCreateAlbum = { name, onCreated -> viewModel.createAlbum(name, onCreated) },
                            onCaptured = { bitmap, preset, albumId ->
                                viewModel.saveCameraCapture(bitmap, preset, albumId)
                            },
                            onCaptureError = { msg ->
                                android.widget.Toast.makeText(context, msg, android.widget.Toast.LENGTH_SHORT).show()
                            },
                            onPickFromGallery = { launchPickPhotos(lastCameraAlbumId) },
                        )
                    }

                    composable(LumaRoutes.FILTERS) {
                        FilterLabScreen(
                            presets = presets,
                            previewImagePath = allPhotos.firstOrNull()?.preferredThumbPath,
                            onSavePreset = { name, params, existingId ->
                                viewModel.saveCustomPreset(name, params, existingId)
                            },
                            onDeletePreset = viewModel::deleteCustomPreset,
                        )
                    }

                    composable(LumaRoutes.SETTINGS) {
                        LaunchedEffect(Unit) { viewModel.refreshCacheMetrics(context) }
                        SettingsScreen(
                            themeMode = themeMode,
                            albumCount = albums.size,
                            photoCount = allPhotos.size,
                            totalOfflineBytes = totalOfflineBytes,
                            thumbCacheBytes = thumbCacheBytes,
                            shareCacheBytes = shareCacheBytes,
                            isRepairingCache = isRepairingCache,
                            onSelectThemeMode = viewModel::setThemeMode,
                            onVerifyAndRepairCache = { viewModel.verifyAndRepairCache(context) },
                            onClearShareCache = { viewModel.clearShareCache(context, cacheClearedText) },
                        )
                    }
                }
            }
        }
    }
}
