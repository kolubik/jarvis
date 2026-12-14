package com.jarvis.core.designsystem

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

private val LocalJarvisExtendedColors = staticCompositionLocalOf {
    StandardJarvisExtendedColors
}

private val JarvisDarkScheme = darkColorScheme(
    primary = JarvisPalette.CyanCore,
    onPrimary = Color(0xFF031820),
    primaryContainer = JarvisPalette.CyanDim,
    onPrimaryContainer = JarvisPalette.TextPrimary,
    secondary = JarvisPalette.EmeraldCore,
    onSecondary = Color(0xFF031F16),
    secondaryContainer = JarvisPalette.EmeraldDim,
    onSecondaryContainer = JarvisPalette.TextPrimary,
    tertiary = JarvisPalette.AmberWarning,
    onTertiary = Color(0xFF211300),
    background = JarvisPalette.VoidBlack,
    onBackground = JarvisPalette.TextPrimary,
    surface = JarvisPalette.ObsidianSurface,
    onSurface = JarvisPalette.TextPrimary,
    surfaceVariant = JarvisPalette.ObsidianElevated,
    onSurfaceVariant = JarvisPalette.TextSecondary,
    outline = JarvisPalette.Hairline,
    outlineVariant = JarvisPalette.HairlineBright,
    error = JarvisPalette.CrimsonError,
    onError = Color(0xFF2A0505),
)

private val JarvisHighContrastScheme = darkColorScheme(
    primary = JarvisPalette.CyanBright,
    onPrimary = Color(0xFF00141A),
    primaryContainer = Color(0xFF084C61),
    onPrimaryContainer = Color.White,
    secondary = JarvisPalette.EmeraldBright,
    onSecondary = Color(0xFF001A11),
    secondaryContainer = Color(0xFF065F46),
    onSecondaryContainer = Color.White,
    tertiary = JarvisPalette.AmberBright,
    onTertiary = Color(0xFF1E1000),
    background = Color(0xFF020408),
    onBackground = Color.White,
    surface = Color(0xFF0C131E),
    onSurface = Color.White,
    surfaceVariant = Color(0xFF162235),
    onSurfaceVariant = Color(0xFFE2E8F0),
    outline = JarvisPalette.HighContrastHairline,
    outlineVariant = JarvisPalette.CyanBright,
    error = JarvisPalette.CrimsonBright,
    onError = Color(0xFF200000),
)

object JarvisTheme {
    val extended: JarvisExtendedColors
        @Composable
        @ReadOnlyComposable
        get() = LocalJarvisExtendedColors.current
}

@Composable
fun JarvisTheme(
    highContrastHud: Boolean = false,
    content: @Composable () -> Unit,
) {
    val colorScheme = if (highContrastHud) JarvisHighContrastScheme else JarvisDarkScheme
    val extendedColors = if (highContrastHud) {
        HighContrastJarvisExtendedColors
    } else {
        StandardJarvisExtendedColors
    }

    CompositionLocalProvider(LocalJarvisExtendedColors provides extendedColors) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = JarvisTypography,
            shapes = JarvisShapes,
            content = content,
        )
    }
}
