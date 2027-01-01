package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp

enum class BrandAccentTheme(
    val arabicLabel: String,
    val primary: Color,
    val primaryBright: Color,
    val container: Color
) {
    GOLD("أسود وذهبي ملكي", RoyalGold, ChampagneGold, GoldContainer),
    EMERALD("أسود وزمردي", EmeraldAccent, EmeraldBright, EmeraldContainer),
    CYAN("أسود وسماوي", CyanAccent, Color(0xFF67E8F9), CyanContainer),
    ROYAL_PURPLE("أسود وأرجواني", PurpleAccent, Color(0xFFE9D5FF), PurpleContainer);

    companion object {
        fun fromRaw(raw: String?): BrandAccentTheme =
            entries.firstOrNull { it.name == raw } ?: GOLD
    }
}

val LocalBrandAccent = staticCompositionLocalOf { BrandAccentTheme.GOLD }

private fun buildDarkScheme(accent: BrandAccentTheme) = darkColorScheme(
    primary = accent.primary,
    onPrimary = ObsidianVoid,
    primaryContainer = accent.container,
    onPrimaryContainer = accent.primaryBright,
    secondary = EmeraldWhatsApp,
    onSecondary = ObsidianVoid,
    secondaryContainer = EmeraldContainer,
    onSecondaryContainer = EmeraldBright,
    tertiary = AmberWarning,
    onTertiary = ObsidianVoid,
    tertiaryContainer = AmberContainer,
    onTertiaryContainer = AmberWarning,
    background = ObsidianDeep,
    onBackground = TextPrimary,
    surface = ObsidianSurface,
    onSurface = TextPrimary,
    surfaceVariant = ObsidianCard,
    onSurfaceVariant = TextSecondary,
    surfaceContainerLowest = ObsidianVoid,
    surfaceContainerLow = ObsidianDeep,
    surfaceContainer = ObsidianCard,
    surfaceContainerHigh = ObsidianCardElevated,
    outline = ObsidianBorder,
    outlineVariant = ObsidianBorder,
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
    brandAccent: BrandAccentTheme = BrandAccentTheme.GOLD,
    content: @Composable () -> Unit
) {
    CompositionLocalProvider(
        LocalLayoutDirection provides LayoutDirection.Rtl,
        LocalBrandAccent provides brandAccent
    ) {
        MaterialTheme(
            colorScheme = buildDarkScheme(brandAccent),
            typography = Typography,
            shapes = FaizShapes,
            content = content
        )
    }
}
