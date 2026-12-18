package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp

private val FaizDarkColorScheme = darkColorScheme(
    primary = CyanGlow,
    onPrimary = NavyVoid,
    primaryContainer = CyanContainer,
    onPrimaryContainer = CyanGlow,
    secondary = EmeraldWhatsApp,
    onSecondary = NavyVoid,
    secondaryContainer = EmeraldContainer,
    onSecondaryContainer = EmeraldBright,
    tertiary = AmberWarning,
    onTertiary = NavyVoid,
    tertiaryContainer = AmberContainer,
    onTertiaryContainer = AmberWarning,
    background = NavyDeep,
    onBackground = TextPrimary,
    surface = NavySurface,
    onSurface = TextPrimary,
    surfaceVariant = NavyCard,
    onSurfaceVariant = TextSecondary,
    surfaceContainerLowest = NavyVoid,
    surfaceContainerLow = NavyDeep,
    surfaceContainer = NavyCard,
    surfaceContainerHigh = NavyCardElevated,
    outline = NavyBorder,
    outlineVariant = NavyBorder,
    error = CrimsonError,
    onError = TextPrimary,
    errorContainer = CrimsonContainer,
    onErrorContainer = CrimsonError
)

private val FaizShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(20.dp),
    extraLarge = RoundedCornerShape(24.dp)
)

@Composable
fun FaizAiTheme(
    content: @Composable () -> Unit
) {
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
        MaterialTheme(
            colorScheme = FaizDarkColorScheme,
            typography = Typography,
            shapes = FaizShapes,
            content = content
        )
    }
}
