package com.example.ui.theme

import android.app.Activity
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat

private val KasirKuDarkColorScheme = darkColorScheme(
    primary = MoneyEmerald,
    onPrimary = Color(0xFF042218),
    primaryContainer = MoneyEmeraldDeep,
    onPrimaryContainer = MoneyMintText,
    secondary = MoneyEmeraldBright,
    onSecondary = Color(0xFF05241A),
    secondaryContainer = ObsidianSurfaceHigh,
    onSecondaryContainer = TextPrimary,
    tertiary = StatusInfo,
    onTertiary = Color(0xFF042333),
    tertiaryContainer = StatusInfoBg,
    onTertiaryContainer = Color(0xFFBAE6FD),
    background = ObsidianBg,
    onBackground = TextPrimary,
    surface = ObsidianSurface,
    onSurface = TextPrimary,
    surfaceVariant = ObsidianSurfaceMid,
    onSurfaceVariant = TextSecondary,
    surfaceContainerLowest = ObsidianBg,
    surfaceContainerLow = ObsidianSurfaceLow,
    surfaceContainer = ObsidianSurfaceMid,
    surfaceContainerHigh = ObsidianSurfaceHigh,
    surfaceContainerHighest = Color(0xFF283830),
    outline = ObsidianOutline,
    outlineVariant = ObsidianOutlineSoft,
    error = StatusDanger,
    onError = Color.White,
    errorContainer = StatusDangerBg,
    onErrorContainer = Color(0xFFFCA5A5)
)

val KasirKuShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(20.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun KasirKuTheme(
    content: @Composable () -> Unit
) {
    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window ?: return@SideEffect
            WindowCompat.getInsetsController(window, view).apply {
                isAppearanceLightStatusBars = false
                isAppearanceLightNavigationBars = false
            }
        }
    }

    MaterialTheme(
        colorScheme = KasirKuDarkColorScheme,
        typography = KasirKuTypography,
        shapes = KasirKuShapes,
        content = content
    )
}
