package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.example.data.preferences.ThemeMode
import com.example.data.preferences.ThemeResolver

private val DarkColorScheme = darkColorScheme(
    primary = RoyalBluePrimary,
    onPrimary = OnRoyalBlue,
    primaryContainer = RoyalBlueContainer,
    onPrimaryContainer = RoyalBlueGlow,
    secondary = MintEmerald,
    onSecondary = OnMintEmerald,
    secondaryContainer = MintEmeraldContainer,
    onSecondaryContainer = MintEmerald,
    tertiary = IndigoTertiary,
    onTertiary = Color(0xFF0E0B38),
    tertiaryContainer = IndigoTertiaryContainer,
    onTertiaryContainer = IndigoTertiary,
    error = CoralError,
    onError = Color(0xFF2D0606),
    errorContainer = CoralErrorContainer,
    onErrorContainer = CoralError,
    background = SapphireBg,
    onBackground = TextPrimaryDark,
    surface = SapphireSurface,
    onSurface = TextPrimaryDark,
    surfaceVariant = SapphireSurfaceVariant,
    onSurfaceVariant = TextSecondaryDark,
    surfaceContainerLowest = SapphireBg,
    surfaceContainerLow = SapphireSurfaceLow,
    surfaceContainer = SapphireSurfaceVariant,
    surfaceContainerHigh = SapphireSurfaceHigh,
    surfaceContainerHighest = SapphireSurfaceHighest,
    outline = SapphireOutline,
    outlineVariant = SapphireOutlineSubtle
)

private val LightColorScheme = lightColorScheme(
    primary = LightPrimary,
    onPrimary = Color.White,
    primaryContainer = LightPrimaryContainer,
    onPrimaryContainer = Color(0xFF1E3A8A),
    secondary = LightSecondary,
    onSecondary = Color.White,
    secondaryContainer = LightSecondaryContainer,
    onSecondaryContainer = Color(0xFF065F46),
    tertiary = LightTertiary,
    onTertiary = Color.White,
    tertiaryContainer = LightTertiaryContainer,
    onTertiaryContainer = LightOnTertiaryContainer,
    error = LightError,
    onError = Color.White,
    errorContainer = LightErrorContainer,
    onErrorContainer = LightOnErrorContainer,
    background = LightBg,
    onBackground = TextPrimaryLight,
    surface = LightSurface,
    onSurface = TextPrimaryLight,
    surfaceVariant = LightSurfaceVariant,
    onSurfaceVariant = TextSecondaryLight,
    surfaceContainerLowest = LightSurface,
    surfaceContainerLow = LightSurfaceLow,
    surfaceContainer = LightSurfaceContainer,
    surfaceContainerHigh = LightSurfaceContainerHigh,
    surfaceContainerHighest = LightSurfaceContainerHighest,
    outline = LightOutline,
    outlineVariant = Color(0xFFE2E8F0)
)

val KilatShapes = Shapes(
    extraSmall = RoundedCornerShape(10.dp),
    small = RoundedCornerShape(14.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(30.dp)
)

@Composable
fun KilatDropTheme(
    themeMode: ThemeMode = ThemeMode.SYSTEM,
    content: @Composable () -> Unit
) {
    val isDarkTheme = ThemeResolver.resolveIsDarkTheme(
        mode = themeMode,
        systemIsDark = isSystemInDarkTheme()
    )
    val colorScheme = if (isDarkTheme) DarkColorScheme else LightColorScheme

    MaterialTheme(
        colorScheme = colorScheme,
        typography = Typography,
        shapes = KilatShapes,
        content = content
    )
}
