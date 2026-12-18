package com.yue.health.core.design

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val LightColors = lightColorScheme(
    // 主色 = 墨色：主按钮、选中态用墨色反白
    primary = InkLight,
    onPrimary = Color.White,
    primaryContainer = FieldLight,
    onPrimaryContainer = InkLight,
    secondary = BodyTeal,
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFDCEFEA),
    onSecondaryContainer = Color(0xFF0E3B35),
    tertiary = WarnLight,
    onTertiary = Color.White,
    tertiaryContainer = WarnContainerLight,
    onTertiaryContainer = OnWarnContainerLight,
    background = PaperLight,
    onBackground = InkLight,
    surface = CardLight,
    onSurface = InkLight,
    surfaceVariant = FieldLight,
    onSurfaceVariant = InkSoftLight,
    surfaceContainer = CardLight,
    surfaceContainerHigh = CardLight,
    surfaceContainerHighest = FieldLight,
    surfaceContainerLow = CardLight,
    surfaceContainerLowest = PaperLight,
    outline = LineLight,
    outlineVariant = LineSoftLight,
    error = ErrorLight,
    onError = Color.White,
    errorContainer = ErrorContainerLight,
    onErrorContainer = OnErrorContainerLight,
    scrim = ScrimLight
)

private val DarkColors = darkColorScheme(
    primary = InkDark,
    onPrimary = Color(0xFF1A1918),
    primaryContainer = FieldDark,
    onPrimaryContainer = InkDark,
    secondary = Color(0xFF5DB8AA),
    onSecondary = Color(0xFF062E29),
    secondaryContainer = Color(0xFF1D403A),
    onSecondaryContainer = Color(0xFFC7EFE9),
    tertiary = WarnDark,
    onTertiary = Color(0xFF3A2600),
    tertiaryContainer = WarnContainerDark,
    onTertiaryContainer = OnWarnContainerDark,
    background = PaperDark,
    onBackground = InkDark,
    surface = CardDark,
    onSurface = InkDark,
    surfaceVariant = FieldDark,
    onSurfaceVariant = InkSoftDark,
    surfaceContainer = CardDark,
    surfaceContainerHigh = CardDark,
    surfaceContainerHighest = FieldDark,
    surfaceContainerLow = CardDark,
    surfaceContainerLowest = PaperDark,
    outline = LineDark,
    outlineVariant = LineSoftDark,
    error = ErrorDark,
    onError = Color(0xFF3B0A0B),
    errorContainer = ErrorContainerDark,
    onErrorContainer = OnErrorContainerDark,
    scrim = ScrimDark
)

/**
 * 固定品牌色主题，不启用系统动态取色（dynamicColor），
 * 避免壁纸取色破坏经期 / 排卵期等语义色。
 */
@Composable
fun HealthTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = if (darkTheme) DarkColors else LightColors,
        typography = AppTypography,
        content = content
    )
}
