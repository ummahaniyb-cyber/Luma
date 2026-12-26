package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp
import com.example.model.ThemeMode

private val LumaDarkColorScheme = darkColorScheme(
    primary = VermilionDark,
    onPrimary = VermilionDarkOn,
    primaryContainer = VermilionDarkContainer,
    onPrimaryContainer = VermilionDarkOnContainer,
    secondary = StudioTealDark,
    onSecondary = StudioTealDarkOn,
    secondaryContainer = StudioTealDarkContainer,
    onSecondaryContainer = StudioTealDarkOnContainer,
    tertiary = ChampagneDark,
    onTertiary = ChampagneDarkOn,
    background = ObsidianBg,
    onBackground = ObsidianOnSurface,
    surface = ObsidianSurface,
    onSurface = ObsidianOnSurface,
    surfaceVariant = ObsidianSurfaceHigh,
    onSurfaceVariant = ObsidianOnSurfaceVariant,
    surfaceContainerLowest = ObsidianBg,
    surfaceContainerLow = ObsidianSurfaceLow,
    surfaceContainer = ObsidianSurface,
    surfaceContainerHigh = ObsidianSurfaceHigh,
    surfaceContainerHighest = ObsidianSurfaceHighest,
    outline = ObsidianOutline,
    outlineVariant = ObsidianOutlineVariant,
)

private val LumaLightColorScheme = lightColorScheme(
    primary = VermilionLight,
    onPrimary = VermilionLightOn,
    primaryContainer = VermilionLightContainer,
    onPrimaryContainer = VermilionLightOnContainer,
    secondary = StudioTealLight,
    onSecondary = StudioTealLightOn,
    secondaryContainer = StudioTealLightContainer,
    onSecondaryContainer = StudioTealLightOnContainer,
    tertiary = ChampagneLight,
    onTertiary = ChampagneLightOn,
    background = PaperBg,
    onBackground = PaperOnSurface,
    surface = PaperSurface,
    onSurface = PaperOnSurface,
    surfaceVariant = PaperSurfaceHigh,
    onSurfaceVariant = PaperOnSurfaceVariant,
    surfaceContainerLowest = PaperSurface,
    surfaceContainerLow = PaperSurfaceLow,
    surfaceContainer = PaperBg,
    surfaceContainerHigh = PaperSurfaceHigh,
    surfaceContainerHighest = PaperSurfaceHighest,
    outline = PaperOutline,
    outlineVariant = PaperOutlineVariant,
)

val LumaShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(32.dp),
)

@Composable
fun LumaTheme(
    themeMode: ThemeMode = ThemeMode.SYSTEM,
    content: @Composable () -> Unit,
) {
    val isDark = when (themeMode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.DARK -> true
        ThemeMode.LIGHT -> false
    }
    val colorScheme = if (isDark) LumaDarkColorScheme else LumaLightColorScheme

    MaterialTheme(
        colorScheme = colorScheme,
        typography = LumaTypography,
        shapes = LumaShapes,
        content = content,
    )
}
