package com.example.ui.theme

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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp

// Baseline fallback schemes, used on API < 31 where dynamic color is unavailable.
private val ThumbPadDarkScheme = darkColorScheme(
    primary = CyanElectric,
    onPrimary = Color(0xFF00242A),
    primaryContainer = CyanContainerDark,
    onPrimaryContainer = Color(0xFF9AF4FD),
    secondary = Color(0xFF81B9D6),
    onSecondary = Color(0xFF0A2433),
    secondaryContainer = SlateCardDark,
    onSecondaryContainer = TextPrimaryDark,
    tertiary = AmberDragLock,
    onTertiary = Color(0xFF331100),
    tertiaryContainer = AmberContainerDark,
    onTertiaryContainer = Color(0xFFFFD3C2),
    background = SlateObsidian,
    onBackground = TextPrimaryDark,
    surface = SlateSurfaceDark,
    onSurface = TextPrimaryDark,
    surfaceVariant = SlateCardDark,
    onSurfaceVariant = TextSecondaryDark,
    outline = SlateOutlineDark,
    outlineVariant = Color(0xFF223044),
)

private val ThumbPadLightScheme = lightColorScheme(
    primary = CyanDeep,
    onPrimary = Color.White,
    primaryContainer = CyanContainerLight,
    onPrimaryContainer = Color(0xFF003239),
    secondary = Color(0xFF3A5C75),
    onSecondary = Color.White,
    secondaryContainer = SlateCardLight,
    onSecondaryContainer = TextPrimaryLight,
    tertiary = Color(0xFFD9531E),
    onTertiary = Color.White,
    tertiaryContainer = AmberContainerLight,
    onTertiaryContainer = Color(0xFF471804),
    background = AlabasterBg,
    onBackground = TextPrimaryLight,
    surface = AlabasterSurface,
    onSurface = TextPrimaryLight,
    surfaceVariant = SlateCardLight,
    onSurfaceVariant = TextSecondaryLight,
    outline = SlateOutlineLight,
    outlineVariant = Color(0xFFD8E2EE),
)

// Clean, moderately rounded geometry — closer to system-app surfaces
// than the previous extra-round expressive scale.
val ThumbPadShapes = Shapes(
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(32.dp),
)

@Composable
fun ThumbPadTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    dynamicColor: Boolean = true,
    content: @Composable () -> Unit,
) {
    val context = LocalContext.current
    val colorScheme = when {
        // Material You: derive the scheme from the user's wallpaper (Android 12+).
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }
        darkTheme -> ThumbPadDarkScheme
        else -> ThumbPadLightScheme
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = ThumbPadTypography,
        shapes = ThumbPadShapes,
        content = content,
    )
}
