package com.example.overlay

import android.content.Context
import android.content.res.Configuration
import android.graphics.Color as AndroidColor
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.core.content.ContextCompat

/** Replace the alpha channel of an ARGB color. */
internal fun withAlpha(color: Int, alpha: Int): Int =
    AndroidColor.argb(
        alpha.coerceIn(0, 255),
        AndroidColor.red(color),
        AndroidColor.green(color),
        AndroidColor.blue(color),
    )

/**
 * Material You palette for the classic (non-Compose) overlay/cursor views.
 *
 * On Android 12+ the roles are resolved from the framework's dynamic
 * `system_accent*` / `system_neutral*` tonal resources, which follow the
 * user's wallpaper. Resource suffixes are tonal-palette tones x10
 * (e.g. `_400` is tone 40, `_800` is tone 80), matching the light/dark
 * role tones used by Compose's `dynamicLightColorScheme` /
 * `dynamicDarkColorScheme`. Below API 31 the original ThumbPad palette
 * is used as the baseline fallback.
 */
class OverlayPalette(
    val primary: Int,
    val secondary: Int,
    val tertiary: Int,
    val tertiaryContainer: Int,
    val darkest: Int,
    val lightest: Int,
    val padGradientColors: IntArray,
) {
    companion object {
        val Default = OverlayPalette(
            primary = AndroidColor.parseColor("#38E8F5"),
            secondary = AndroidColor.parseColor("#A78BFA"),
            tertiary = AndroidColor.parseColor("#FF7A45"),
            tertiaryContainer = AndroidColor.parseColor("#FFF4EE"),
            darkest = AndroidColor.parseColor("#0B111B"),
            lightest = AndroidColor.WHITE,
            padGradientColors = intArrayOf(
                AndroidColor.argb(215, 24, 37, 56),
                AndroidColor.argb(198, 13, 21, 34),
                AndroidColor.argb(220, 8, 14, 24),
            ),
        )

        fun fromContext(context: Context): OverlayPalette {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return Default
            return dynamicPalette(context)
        }

        @RequiresApi(Build.VERSION_CODES.S)
        private fun dynamicPalette(context: Context): OverlayPalette {
            val dark = (context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
                Configuration.UI_MODE_NIGHT_YES

            fun sys(resId: Int, fallback: Int): Int =
                runCatching { ContextCompat.getColor(context, resId) }.getOrDefault(fallback)

            // The pad disc stays dark over any app for contrast, so its
            // gradient always uses dark neutral tones regardless of mode.
            return OverlayPalette(
                primary = sys(
                    if (dark) android.R.color.system_accent1_800 else android.R.color.system_accent1_400,
                    Default.primary,
                ),
                secondary = sys(
                    if (dark) android.R.color.system_accent2_800 else android.R.color.system_accent2_400,
                    Default.secondary,
                ),
                tertiary = sys(
                    if (dark) android.R.color.system_accent3_800 else android.R.color.system_accent3_400,
                    Default.tertiary,
                ),
                tertiaryContainer = sys(android.R.color.system_accent3_900, Default.tertiaryContainer),
                darkest = sys(android.R.color.system_neutral1_100, Default.darkest),
                lightest = sys(android.R.color.system_neutral1_1000, Default.lightest),
                padGradientColors = intArrayOf(
                    withAlpha(sys(android.R.color.system_neutral2_200, Default.padGradientColors[0]), 215),
                    withAlpha(sys(android.R.color.system_neutral1_100, Default.padGradientColors[1]), 198),
                    withAlpha(sys(android.R.color.system_neutral1_100, Default.padGradientColors[2]), 220),
                ),
            )
        }
    }
}
