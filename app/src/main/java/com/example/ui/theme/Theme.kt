package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

@Immutable
data class HyperLockExtendedColors(
    val verified: Color,
    val verifiedContainer: Color,
    val warning: Color,
    val warningContainer: Color,
    val outlineSoft: Color,
    val codeBackground: Color,
    val textMuted: Color
)

val LocalHyperLockColors = staticCompositionLocalOf {
    HyperLockExtendedColors(
        verified = EmeraldVerify,
        verifiedContainer = EmeraldVerifyContainer,
        warning = SignalAmber,
        warningContainer = SignalAmberContainer,
        outlineSoft = ObsidianOutlineSoft,
        codeBackground = ObsidianBg,
        textMuted = TextMutedDark
    )
}

private val HyperLockDarkScheme = darkColorScheme(
    primary = HyperCyan,
    onPrimary = OnHyperCyan,
    primaryContainer = HyperCyanContainer,
    onPrimaryContainer = HyperCyan,
    secondary = SignalAmber,
    onSecondary = Color(0xFF241700),
    secondaryContainer = SignalAmberContainer,
    onSecondaryContainer = OnSignalAmber,
    tertiary = EmeraldVerify,
    onTertiary = Color(0xFF002110),
    tertiaryContainer = EmeraldVerifyContainer,
    onTertiaryContainer = EmeraldVerify,
    error = CrimsonError,
    onError = Color(0xFF2B0004),
    errorContainer = CrimsonErrorContainer,
    onErrorContainer = Color(0xFFFFB4B4),
    background = ObsidianBg,
    onBackground = TextPrimaryDark,
    surface = ObsidianSurface,
    onSurface = TextPrimaryDark,
    surfaceVariant = ObsidianSurfaceHigh,
    onSurfaceVariant = TextSecondaryDark,
    surfaceContainerLowest = ObsidianBg,
    surfaceContainerLow = ObsidianSurface,
    surfaceContainer = ObsidianSurfaceHigh,
    surfaceContainerHigh = ObsidianSurfaceHighest,
    surfaceContainerHighest = Color(0xFF293449),
    outline = ObsidianOutline,
    outlineVariant = ObsidianOutlineSoft
)

private val HyperLockLightScheme = lightColorScheme(
    primary = CyanPrimaryLight,
    onPrimary = OnCyanLight,
    primaryContainer = CyanContainerLight,
    onPrimaryContainer = Color(0xFF00363E),
    secondary = AmberSecondaryLight,
    onSecondary = Color.White,
    secondaryContainer = AmberContainerLight,
    onSecondaryContainer = Color(0xFF452B00),
    tertiary = Color(0xFF007A3D),
    onTertiary = Color.White,
    tertiaryContainer = Color(0xFFCFF7E0),
    onTertiaryContainer = Color(0xFF003B1D),
    error = Color(0xFFB3261E),
    onError = Color.White,
    errorContainer = Color(0xFFFCE8E6),
    onErrorContainer = Color(0xFF601410),
    background = SlateBgLight,
    onBackground = TextPrimaryLight,
    surface = SlateSurfaceLight,
    onSurface = TextPrimaryLight,
    surfaceVariant = SlateSurfaceHighLight,
    onSurfaceVariant = TextSecondaryLight,
    surfaceContainerLowest = SlateSurfaceLight,
    surfaceContainerLow = Color(0xFFF8FAFC),
    surfaceContainer = SlateSurfaceHighLight,
    surfaceContainerHigh = Color(0xFFE2E8F0),
    surfaceContainerHighest = Color(0xFFD5DDE8),
    outline = SlateOutlineLight,
    outlineVariant = Color(0xFFE2E8F0)
)

private val HyperLockShapes = Shapes(
    small = RoundedCornerShape(8.dp),
    medium = RoundedCornerShape(12.dp),
    large = RoundedCornerShape(16.dp),
    extraLarge = RoundedCornerShape(22.dp)
)

enum class ThemeMode {
    DARK, LIGHT, SYSTEM
}

@Composable
fun HyperLockTheme(
    themeMode: ThemeMode = ThemeMode.DARK,
    content: @Composable () -> Unit
) {
    val isDark = when (themeMode) {
        ThemeMode.DARK -> true
        ThemeMode.LIGHT -> false
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
    }

    val colorScheme = if (isDark) HyperLockDarkScheme else HyperLockLightScheme
    val extendedColors = if (isDark) {
        HyperLockExtendedColors(
            verified = EmeraldVerify,
            verifiedContainer = EmeraldVerifyContainer,
            warning = SignalAmber,
            warningContainer = SignalAmberContainer,
            outlineSoft = ObsidianOutlineSoft,
            codeBackground = Color(0xFF080A0F),
            textMuted = TextMutedDark
        )
    } else {
        HyperLockExtendedColors(
            verified = Color(0xFF007A3D),
            verifiedContainer = Color(0xFFCFF7E0),
            warning = Color(0xFF8C5A00),
            warningContainer = Color(0xFFFFEBC2),
            outlineSoft = Color(0xFFE2E8F0),
            codeBackground = Color(0xFFF1F5F9),
            textMuted = Color(0xFF64748B)
        )
    }

    CompositionLocalProvider(LocalHyperLockColors provides extendedColors) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = HyperLockTypography,
            shapes = HyperLockShapes,
            content = content
        )
    }
}
