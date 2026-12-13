package com.mohamedzayed.devlens

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * Self-contained developer utility theme for DevLens.
 * Keeps DevLens visually distinct from the host application by default, while allowing
 * host apps to supply custom [DevLensColors] derived from their own design system.
 */
@Immutable
data class DevLensColors(
    val surface: Color,
    val surfaceElevated: Color,
    val surfaceControl: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val accent: Color,
    val onAccent: Color,
    val destructive: Color,
    val hairline: Color,
    val hudSurface: Color,
    val hudText: Color,
    val hudAccent: Color,
    val selectionFill: Color
) {
    companion object {
        /**
         * Derives a [DevLensColors] palette from any host Material 3 [ColorScheme].
         * Useful for aligning the DevLens HUD with your project's own design system tokens.
         */
        fun fromColorScheme(
            colorScheme: ColorScheme,
            isDark: Boolean = false
        ): DevLensColors = DevLensColors(
            surface = colorScheme.surface,
            surfaceElevated = colorScheme.surfaceContainerHigh,
            surfaceControl = colorScheme.surfaceVariant,
            textPrimary = colorScheme.onSurface,
            textSecondary = colorScheme.onSurfaceVariant,
            accent = colorScheme.primary,
            onAccent = colorScheme.onPrimary,
            destructive = colorScheme.error,
            hairline = colorScheme.outlineVariant.copy(alpha = if (isDark) 0.35f else 0.25f),
            hudSurface = colorScheme.inverseSurface.copy(alpha = 0.94f),
            hudText = colorScheme.inverseOnSurface,
            hudAccent = colorScheme.primary,
            selectionFill = colorScheme.primary.copy(alpha = if (isDark) 0.16f else 0.12f)
        )
    }
}

object DevLensTokens {
    val RadiusMenu = 18.dp
    val RadiusInner = 12.dp
    val RadiusControl = 10.dp
    val RadiusCapsule = 999.dp
    val HairlineWidth = 0.5.dp
    val MinTouchTarget = 44.dp
    val LauncherSize = 44.dp

    val DarkColors = DevLensColors(
        surface = Color(0xFF1C1C1E),
        surfaceElevated = Color(0xFF2C2C2E),
        surfaceControl = Color(0xFF3A3A3C),
        textPrimary = Color(0xFFF5F5F7),
        textSecondary = Color(0xFFAEAEB2),
        accent = Color(0xFF0A84FF),
        onAccent = Color(0xFFFFFFFF),
        destructive = Color(0xFFFF453A),
        hairline = Color(0x24FFFFFF),
        hudSurface = Color(0xEB1C1C1E),
        hudText = Color(0xFFF5F5F7),
        hudAccent = Color(0xFF64D2FF),
        selectionFill = Color(0x180A84FF)
    )

    val LightColors = DevLensColors(
        surface = Color(0xFFF9F9FB),
        surfaceElevated = Color(0xFFFFFFFF),
        surfaceControl = Color(0xFFE5E5EA),
        textPrimary = Color(0xFF1D1D1F),
        textSecondary = Color(0xFF6E6E73),
        accent = Color(0xFF007AFF),
        onAccent = Color(0xFFFFFFFF),
        destructive = Color(0xFFFF3B30),
        hairline = Color(0x1F000000),
        hudSurface = Color(0xEB1C1C1E),
        hudText = Color(0xFFF5F5F7),
        hudAccent = Color(0xFF64D2FF),
        selectionFill = Color(0x14007AFF)
    )

    val MenuShape = RoundedCornerShape(RadiusMenu)
    val InnerShape = RoundedCornerShape(RadiusInner)
    val ControlShape = RoundedCornerShape(RadiusControl)
    val CapsuleShape = RoundedCornerShape(RadiusCapsule)
}

internal val LocalDevLensColors = staticCompositionLocalOf { DevLensTokens.DarkColors }

@Composable
internal fun DevLensTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    colors: DevLensColors? = null,
    content: @Composable () -> Unit
) {
    val palette = colors ?: if (darkTheme) DevLensTokens.DarkColors else DevLensTokens.LightColors
    val scheme = if (darkTheme) {
        darkColorScheme(
            primary = palette.accent,
            onPrimary = palette.onAccent,
            primaryContainer = palette.surfaceElevated,
            onPrimaryContainer = palette.accent,
            surface = palette.surface,
            onSurface = palette.textPrimary,
            surfaceVariant = palette.surfaceControl,
            onSurfaceVariant = palette.textSecondary,
            outline = palette.hairline,
            outlineVariant = palette.hairline,
            error = palette.destructive
        )
    } else {
        lightColorScheme(
            primary = palette.accent,
            onPrimary = palette.onAccent,
            primaryContainer = palette.surfaceElevated,
            onPrimaryContainer = palette.accent,
            surface = palette.surface,
            onSurface = palette.textPrimary,
            surfaceVariant = palette.surfaceControl,
            onSurfaceVariant = palette.textSecondary,
            outline = palette.hairline,
            outlineVariant = palette.hairline,
            error = palette.destructive
        )
    }
    val typography = Typography(
        titleMedium = TextStyle(fontSize = 16.sp, lineHeight = 20.sp, fontWeight = FontWeight.SemiBold),
        bodyMedium = TextStyle(fontSize = 14.sp, lineHeight = 19.sp, fontWeight = FontWeight.Normal),
        bodySmall = TextStyle(fontSize = 12.sp, lineHeight = 16.sp, fontWeight = FontWeight.Normal),
        labelLarge = TextStyle(fontSize = 14.sp, lineHeight = 18.sp, fontWeight = FontWeight.SemiBold),
        labelMedium = TextStyle(fontSize = 12.sp, lineHeight = 16.sp, fontWeight = FontWeight.Medium)
    )
    CompositionLocalProvider(LocalDevLensColors provides palette) {
        MaterialTheme(colorScheme = scheme, typography = typography, content = content)
    }
}
