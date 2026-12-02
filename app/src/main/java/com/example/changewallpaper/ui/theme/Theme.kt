package com.example.changewallpaper.ui.theme

import android.app.Activity
import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import com.example.changewallpaper.AccentStyle
import com.example.changewallpaper.AppThemeMode

@Composable
fun ChangeWallpaperTheme(
    themeMode: AppThemeMode = AppThemeMode.LIGHT,
    accentStyle: AccentStyle = AccentStyle.MINIMAL,
    content: @Composable () -> Unit
) {
    val dark = when (themeMode) {
        AppThemeMode.SYSTEM -> isSystemInDarkTheme()
        AppThemeMode.LIGHT -> false
        AppThemeMode.DARK -> true
    }
    val context = LocalContext.current
    val scheme = when {
        accentStyle == AccentStyle.DYNAMIC && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S ->
            if (dark) dynamicDarkColorScheme(context).copy(
                background = MinimalDarkBackground,
                surface = MinimalDarkSurface,
                surfaceVariant = MinimalDarkSurfaceVariant,
                surfaceTint = Color.Transparent
            ) else dynamicLightColorScheme(context).copy(
                background = MinimalLightBackground,
                surface = MinimalLightSurface,
                surfaceVariant = MinimalLightSurfaceVariant,
                surfaceTint = Color.Transparent
            )
        accentStyle == AccentStyle.MINIMAL && dark -> darkColorScheme(
            primary = MinimalDarkPrimary,
            onPrimary = Color(0xFF121212),
            primaryContainer = MinimalDarkContainer,
            onPrimaryContainer = Color(0xFFF5F5F7),
            secondary = MinimalDarkSecondary,
            onSecondary = Color(0xFF141414),
            secondaryContainer = Color(0xFF222225),
            onSecondaryContainer = Color(0xFFE5E5EA),
            tertiary = MinimalDarkTertiary,
            tertiaryContainer = Color(0xFF2C2C2E),
            background = MinimalDarkBackground,
            surface = MinimalDarkSurface,
            surfaceVariant = MinimalDarkSurfaceVariant,
            onBackground = Color(0xFFF5F5F7),
            onSurface = Color(0xFFF5F5F7),
            onSurfaceVariant = Color(0xFF98989D),
            outline = MinimalDarkOutline,
            outlineVariant = MinimalDarkOutlineVariant,
            surfaceTint = Color.Transparent
        )
        accentStyle == AccentStyle.MINIMAL -> lightColorScheme(
            primary = MinimalLightPrimary,
            onPrimary = Color.White,
            primaryContainer = MinimalLightContainer,
            onPrimaryContainer = MinimalLightOnSurface,
            secondary = MinimalLightSecondary,
            onSecondary = Color.White,
            secondaryContainer = Color(0xFFF2F2EF),
            onSecondaryContainer = MinimalLightOnSurface,
            tertiary = MinimalLightTertiary,
            tertiaryContainer = Color(0xFFEAEAE6),
            onTertiaryContainer = MinimalLightOnSurface,
            background = MinimalLightBackground,
            surface = MinimalLightSurface,
            surfaceVariant = MinimalLightSurfaceVariant,
            onBackground = MinimalLightOnSurface,
            onSurface = MinimalLightOnSurface,
            onSurfaceVariant = MinimalLightOnSurfaceVariant,
            outline = MinimalLightOutline,
            outlineVariant = MinimalLightOutlineVariant,
            surfaceTint = Color.Transparent
        )
        accentStyle == AccentStyle.LAVENDER && dark -> darkColorScheme(
            primary = LavenderDarkPrimary,
            onPrimary = Color(0xFF281854),
            primaryContainer = LavenderDarkContainer,
            onPrimaryContainer = Color(0xFFEADDFF),
            secondary = LavenderDarkSecondary,
            onSecondary = Color(0xFF332D41),
            secondaryContainer = Color(0xFF2B2735),
            onSecondaryContainer = Color(0xFFE8DEF8),
            tertiary = LavenderDarkTertiary,
            tertiaryContainer = Color(0xFF4A3242),
            background = LavenderDarkBackground,
            surface = LavenderDarkSurface,
            surfaceVariant = LavenderDarkSurfaceVariant,
            outline = MinimalDarkOutline,
            outlineVariant = MinimalDarkOutlineVariant,
            surfaceTint = Color.Transparent
        )
        accentStyle == AccentStyle.LAVENDER -> lightColorScheme(
            primary = LavenderLightPrimary,
            onPrimary = Color.White,
            primaryContainer = LavenderLightContainer,
            onPrimaryContainer = Color(0xFF211840),
            secondary = LavenderLightSecondary,
            onSecondary = Color.White,
            secondaryContainer = Color(0xFFF1EFF7),
            onSecondaryContainer = MinimalLightOnSurface,
            tertiary = LavenderLightTertiary,
            tertiaryContainer = Color(0xFFF5EBF1),
            background = MinimalLightBackground,
            surface = MinimalLightSurface,
            surfaceVariant = MinimalLightSurfaceVariant,
            onBackground = MinimalLightOnSurface,
            onSurface = MinimalLightOnSurface,
            onSurfaceVariant = MinimalLightOnSurfaceVariant,
            outline = MinimalLightOutline,
            outlineVariant = MinimalLightOutlineVariant,
            surfaceTint = Color.Transparent
        )
        accentStyle == AccentStyle.OCEAN && dark -> darkColorScheme(
            primary = OceanDarkPrimary,
            secondary = Color(0xFFB7C9D7),
            tertiary = Color(0xFFC2C2EB),
            primaryContainer = OceanDarkContainer,
            background = GalleryDarkBackground,
            surface = GalleryDarkSurface,
            surfaceVariant = GalleryDarkSurfaceVariant,
            outline = MinimalDarkOutline,
            outlineVariant = MinimalDarkOutlineVariant,
            surfaceTint = Color.Transparent
        )
        accentStyle == AccentStyle.OCEAN -> lightColorScheme(
            primary = OceanLightPrimary,
            onPrimary = Color.White,
            secondary = OceanLightSecondary,
            tertiary = Color(0xFF535E72),
            primaryContainer = OceanLightContainer,
            onPrimaryContainer = Color(0xFF102E40),
            background = MinimalLightBackground,
            surface = MinimalLightSurface,
            surfaceVariant = MinimalLightSurfaceVariant,
            onBackground = MinimalLightOnSurface,
            onSurface = MinimalLightOnSurface,
            onSurfaceVariant = MinimalLightOnSurfaceVariant,
            outline = MinimalLightOutline,
            outlineVariant = MinimalLightOutlineVariant,
            surfaceTint = Color.Transparent
        )
        accentStyle == AccentStyle.SUNSET && dark -> darkColorScheme(
            primary = SunsetDarkPrimary,
            secondary = Color(0xFFE7BDBF),
            tertiary = Color(0xFFE8C084),
            primaryContainer = SunsetDarkContainer,
            background = GalleryDarkBackground,
            surface = GalleryDarkSurface,
            surfaceVariant = GalleryDarkSurfaceVariant,
            outline = MinimalDarkOutline,
            outlineVariant = MinimalDarkOutlineVariant,
            surfaceTint = Color.Transparent
        )
        accentStyle == AccentStyle.SUNSET -> lightColorScheme(
            primary = SunsetLightPrimary,
            onPrimary = Color.White,
            secondary = SunsetLightSecondary,
            tertiary = Color(0xFF70583A),
            primaryContainer = SunsetLightContainer,
            onPrimaryContainer = Color(0xFF42171C),
            background = MinimalLightBackground,
            surface = MinimalLightSurface,
            surfaceVariant = MinimalLightSurfaceVariant,
            onBackground = MinimalLightOnSurface,
            onSurface = MinimalLightOnSurface,
            onSurfaceVariant = MinimalLightOnSurfaceVariant,
            outline = MinimalLightOutline,
            outlineVariant = MinimalLightOutlineVariant,
            surfaceTint = Color.Transparent
        )
        accentStyle == AccentStyle.FOREST && dark -> darkColorScheme(
            primary = ForestDarkPrimary,
            secondary = ForestDarkSecondary,
            tertiary = Color(0xFFA0CED3),
            primaryContainer = ForestDarkContainer,
            background = GalleryDarkBackground,
            surface = GalleryDarkSurface,
            surfaceVariant = GalleryDarkSurfaceVariant,
            outline = MinimalDarkOutline,
            outlineVariant = MinimalDarkOutlineVariant,
            surfaceTint = Color.Transparent
        )
        accentStyle == AccentStyle.FOREST -> lightColorScheme(
            primary = ForestLightPrimary,
            onPrimary = Color.White,
            secondary = ForestLightSecondary,
            tertiary = ForestLightTertiary,
            primaryContainer = ForestLightContainer,
            onPrimaryContainer = Color(0xFF103023),
            background = MinimalLightBackground,
            surface = MinimalLightSurface,
            surfaceVariant = MinimalLightSurfaceVariant,
            onBackground = MinimalLightOnSurface,
            onSurface = MinimalLightOnSurface,
            onSurfaceVariant = MinimalLightOnSurfaceVariant,
            outline = MinimalLightOutline,
            outlineVariant = MinimalLightOutlineVariant,
            surfaceTint = Color.Transparent
        )
        dark -> darkColorScheme(
            primary = MinimalDarkPrimary,
            secondary = MinimalDarkSecondary,
            tertiary = MinimalDarkTertiary,
            primaryContainer = MinimalDarkContainer,
            background = MinimalDarkBackground,
            surface = MinimalDarkSurface,
            surfaceVariant = MinimalDarkSurfaceVariant,
            outline = MinimalDarkOutline,
            outlineVariant = MinimalDarkOutlineVariant,
            surfaceTint = Color.Transparent
        )
        else -> lightColorScheme(
            primary = MinimalLightPrimary,
            onPrimary = Color.White,
            secondary = MinimalLightSecondary,
            tertiary = MinimalLightTertiary,
            primaryContainer = MinimalLightContainer,
            onPrimaryContainer = MinimalLightOnSurface,
            background = MinimalLightBackground,
            surface = MinimalLightSurface,
            surfaceVariant = MinimalLightSurfaceVariant,
            onBackground = MinimalLightOnSurface,
            onSurface = MinimalLightOnSurface,
            onSurfaceVariant = MinimalLightOnSurfaceVariant,
            outline = MinimalLightOutline,
            outlineVariant = MinimalLightOutlineVariant,
            surfaceTint = Color.Transparent
        )
    }

    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window ?: return@SideEffect
            WindowCompat.getInsetsController(window, view).apply {
                isAppearanceLightStatusBars = !dark
                isAppearanceLightNavigationBars = !dark
            }
        }
    }

    val neumorphicColors = if (dark) DarkNeumorphicColors else LightNeumorphicColors

    CompositionLocalProvider(LocalNeumorphicColors provides neumorphicColors) {
        MaterialTheme(
            colorScheme = scheme,
            typography = Typography,
            shapes = GalleryShapes,
            content = content
        )
    }
}

private val GalleryShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(32.dp)
)
