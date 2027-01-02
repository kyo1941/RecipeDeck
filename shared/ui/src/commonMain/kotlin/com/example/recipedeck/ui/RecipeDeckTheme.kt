package com.example.recipedeck.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private val LightColors = lightColorScheme(
    primary = Color(0xFF23633F),
    onPrimary = Color.White,
    primaryContainer = Color(0xFF23633F),
    onPrimaryContainer = Color.White,
    secondary = Color(0xFF23633F),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFE4F0E8),
    onSecondaryContainer = Color(0xFF1B211D),
    background = Color.White,
    onBackground = Color(0xFF1B211D),
    surface = Color.White,
    onSurface = Color(0xFF1B211D),
    surfaceVariant = Color(0xFFEEF0EF),
    onSurfaceVariant = Color(0xFF626B65),
    surfaceTint = Color.White,
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = Color.White,
    surfaceContainer = Color.White,
    surfaceContainerHigh = Color.White,
    surfaceContainerHighest = Color(0xFFE3E7E4),
    outline = Color(0xFF8A938D),
    outlineVariant = Color(0xFFDDE2DE),
    error = Color(0xFFB3261E),
    onError = Color.White,
    errorContainer = Color(0xFFFBECEA),
    onErrorContainer = Color(0xFF8C1D18),
    inverseSurface = Color(0xFF28302B),
    inverseOnSurface = Color(0xFFEBEFEC),
    inversePrimary = Color(0xFF8CCBA2),
)

private val DarkColors = darkColorScheme(
    primary = Color(0xFF8CCBA2),
    onPrimary = Color(0xFF10261A),
    primaryContainer = Color(0xFF8CCBA2),
    onPrimaryContainer = Color(0xFF10261A),
    secondary = Color(0xFF8CCBA2),
    onSecondary = Color(0xFF10261A),
    secondaryContainer = Color(0xFF20382A),
    onSecondaryContainer = Color(0xFFEBEFEC),
    background = Color(0xFF121513),
    onBackground = Color(0xFFEBEFEC),
    surface = Color(0xFF121513),
    onSurface = Color(0xFFEBEFEC),
    surfaceVariant = Color(0xFF272C29),
    onSurfaceVariant = Color(0xFFA2ABA5),
    surfaceTint = Color(0xFF121513),
    surfaceContainerLowest = Color(0xFF121513),
    surfaceContainerLow = Color(0xFF1D211E),
    surfaceContainer = Color(0xFF1D211E),
    surfaceContainerHigh = Color(0xFF242925),
    surfaceContainerHighest = Color(0xFF303632),
    outline = Color(0xFF7A837D),
    outlineVariant = Color(0xFF303632),
    error = Color(0xFFFFB4AB),
    onError = Color(0xFF690005),
    errorContainer = Color(0xFF3B1F1D),
    onErrorContainer = Color(0xFFFFB4AB),
    inverseSurface = Color(0xFFEBEFEC),
    inverseOnSurface = Color(0xFF1B211D),
    inversePrimary = Color(0xFF23633F),
)

private fun textStyle(size: Int, lineHeight: Int, weight: FontWeight = FontWeight.Normal) =
    TextStyle(fontSize = size.sp, lineHeight = lineHeight.sp, fontWeight = weight)

private val RecipeDeckTypography = Typography(
    headlineSmall = textStyle(20, 28, FontWeight.SemiBold),
    titleLarge = textStyle(18, 26, FontWeight.SemiBold),
    titleMedium = textStyle(17, 24, FontWeight.SemiBold),
    titleSmall = textStyle(13, 18, FontWeight.SemiBold),
    bodyLarge = textStyle(16, 24),
    bodyMedium = textStyle(15, 22),
    bodySmall = textStyle(13, 18),
    labelLarge = textStyle(15, 22, FontWeight.SemiBold),
    labelMedium = textStyle(13, 18, FontWeight.SemiBold),
    labelSmall = textStyle(12, 17),
)

private val RecipeDeckShapes = Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(8.dp),
    medium = RoundedCornerShape(12.dp),
    large = RoundedCornerShape(12.dp),
    extraLarge = RoundedCornerShape(16.dp),
)

@Composable
internal fun RecipeDeckTheme(isDark: Boolean = isSystemInDarkTheme(), content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = if (isDark) DarkColors else LightColors,
        shapes = RecipeDeckShapes,
        typography = RecipeDeckTypography,
        content = content,
    )
}
