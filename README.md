# Luma

Luma is a modern Android photo viewer and local media studio built with Kotlin and Jetpack Compose. Browse your photos in a smooth vertical reel, apply custom film-inspired filters directly on-device, capture new shots through a live filtered camera, organize existing phone albums with offline caching, and share edited images straight to social apps.

## Features

- **Vertical Photo Reel**: Full-screen vertical pager with smooth parallax transitions, tap to hide controls, double-tap to favorite, pinch-to-zoom, and press-and-hold to compare the original photo.
- **Custom Filters & Filter Lab**: Built-in presets plus fine-tune sliders for brightness, contrast, saturation, warmth, tint, fade, and radial vignette. Save your own reusable custom presets locally.
- **Live Filtered Camera**: Built-in CameraX capture screen with real-time filter previews, flash toggle, front/rear camera switching, and album targeting that saves filtered photos directly offline.
- **Phone Albums & Offline Storage**:
  - Automatically indexes existing phone albums once photo access is granted (preserving exact album names).
  - Supports manual importing through the Android Photo Picker or folder selection (scans subfolders recursively with SHA-256 deduplication).
  - One-tap offline saving with disk-backed thumbnails, album search/sorting, incremental syncing, and cache verification/repair.
  - Supports common image formats including JPG, JPEG, JFIF, PNG, WebP, HEIC, HEIF, GIF, BMP, AVIF, TIFF, and DNG.
- **Direct Sharing & Export**: Bakes the active filter into a high-quality JPEG and opens the native Android share sheet for social media apps, or exports directly to your device gallery.
- **Themes & Adaptive Layout**: Switch between Light, Dark, and System themes, with smooth transition animations, gesture navigation support, and responsive bottom bar / navigation rail layouts.

## Tech Stack

- **UI**: Jetpack Compose, Material Design 3, adaptive Navigation Compose
- **Local Data**: Room database (albums, photos, filter presets), Preferences DataStore (theme & settings)
- **Media & Camera**: CameraX, Coil image loading with memory/disk caching, Android `MediaStore` & Storage Access Framework (SAF)
- **Language & Architecture**: Kotlin, Coroutines & StateFlow, MVVM with manual `AppContainer` dependency injection

## Getting the APK

### Option 1: Build automatically on GitHub (no computer required)
1. Push this repository to GitHub.
2. Open the **Actions** tab in your GitHub repository.
3. Wait for the **Build Luma APK** workflow to finish (or tap **Run workflow** to trigger it manually).
4. Open the completed run, download **Luma-APK** from **Artifacts**, unzip the file on your Android phone, and install `app-debug.apk`.

### Option 2: Build in Android Studio
1. Clone or download this repository and open it in Android Studio.
2. Let Gradle sync.
3. Select **Build → Build Bundle(s) / APK(s) → Build APK(s)**.
4. Copy the generated APK from `app/build/outputs/apk/debug/app-debug.apk` to your device and install it.

## Permissions

- **Photos / Media** (`READ_MEDIA_IMAGES`, `READ_MEDIA_VISUAL_USER_SELECTED`, and `READ_EXTERNAL_STORAGE` on Android 12 and lower): Used to read and display your existing phone albums directly without manual importing.
- **Camera** (`CAMERA`): Optional; requested only when opening the built-in filtered camera.

All photos, edits, presets, and cached files remain strictly on your device.

## License

This project is intended for personal and educational use. Update this section with your preferred license before distributing.
