package com.sukisu.nova.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import com.materialkolor.PaletteStyle
import com.materialkolor.dynamiccolor.ColorSpec
import com.sukisu.nova.ui.LocalUiMode
import com.sukisu.nova.ui.UiMode
import dev.adbp.console.data.AppPrefs
import top.yukonga.miuix.kmp.blur.LayerBackdrop

/*
 * Theme pipeline adapted from SukiSU-Nova (GPL-3.0):
 * manager/app/src/main/java/com/sukisu/nova/ui/theme/Theme.kt
 * The KernelSU-specific settings repository was replaced with AdbLink's AppPrefs.
 */

enum class ColorMode(val value: Int) {
    SYSTEM(0),
    LIGHT(1),
    DARK(2),
    MONET_SYSTEM(3),
    MONET_LIGHT(4),
    MONET_DARK(5),
    DARK_AMOLED(6);

    companion object {
        fun fromValue(value: Int) = entries.find { it.value == value } ?: SYSTEM
    }

    val isSystem: Boolean get() = value == 0 || value == 3
    val isDark: Boolean get() = value == 2 || value == 5 || value == 6
    val isAmoled: Boolean get() = value == 6
    val isMonet: Boolean get() = value >= 3

    fun toNonMonetMode(): Int = when (this) {
        MONET_SYSTEM -> 0
        MONET_LIGHT -> 1
        MONET_DARK, DARK_AMOLED -> 2
        else -> value
    }

    fun toMonetMode(): Int = when (this) {
        SYSTEM -> 3
        LIGHT -> 4
        DARK -> 5
        else -> value
    }
}

data class AppSettings(
    val colorMode: ColorMode,
    val keyColor: Int,
    val paletteStyle: PaletteStyle,
    val colorSpec: ColorSpec.SpecVersion,
)

val PaletteStyle.supportsSpec2025: Boolean
    get() = this == PaletteStyle.TonalSpot ||
            this == PaletteStyle.Neutral ||
            this == PaletteStyle.Vibrant ||
            this == PaletteStyle.Expressive

fun ColorSpec.SpecVersion.effectiveFor(style: PaletteStyle): ColorSpec.SpecVersion =
    if (this == ColorSpec.SpecVersion.SPEC_2025 && !style.supportsSpec2025) {
        ColorSpec.SpecVersion.SPEC_2021
    } else {
        this
    }

object ThemeController {
    fun getAppSettings(): AppSettings {
        val uiMode = AppPrefs.uiMode
        var colorModeValue = AppPrefs.themeMode

        if (uiMode == "miuix") {
            val miuixMonet = AppPrefs.miuixMonet
            val colorMode = ColorMode.fromValue(colorModeValue)
            colorModeValue = if (!miuixMonet && colorMode.isMonet) {
                colorMode.toNonMonetMode()
            } else if (miuixMonet && !colorMode.isMonet) {
                colorMode.toMonetMode()
            } else {
                colorModeValue
            }
        }

        val colorMode = ColorMode.fromValue(colorModeValue)
        val paletteStyle = try {
            PaletteStyle.valueOf(AppPrefs.colorStyle)
        } catch (_: Exception) {
            PaletteStyle.TonalSpot
        }
        val colorSpec = try {
            ColorSpec.SpecVersion.valueOf(AppPrefs.colorSpec)
        } catch (_: Exception) {
            ColorSpec.SpecVersion.SPEC_2025
        }

        return AppSettings(
            colorMode = colorMode,
            keyColor = AppPrefs.keyColor,
            paletteStyle = paletteStyle,
            colorSpec = colorSpec,
        )
    }
}

@Composable
fun AdbLinkTheme(
    appSettings: AppSettings = ThemeController.getAppSettings(),
    uiMode: UiMode = LocalUiMode.current,
    content: @Composable () -> Unit
) {
    CompositionLocalProvider(
        LocalColorMode provides appSettings.colorMode.value,
        LocalAppSettings provides appSettings,
        LocalUiMode provides uiMode,
    ) {
        when (uiMode) {
            UiMode.Miuix -> MiuixKernelSUTheme(
                appSettings = appSettings,
                content = content
            )

            UiMode.Material -> MaterialKernelSUTheme(
                appSettings = appSettings,
                content = content
            )
        }
    }
}

@Composable
@ReadOnlyComposable
fun isInDarkTheme(): Boolean {
    return when (LocalColorMode.current) {
        1, 4 -> false
        2, 5, 6 -> true
        else -> isSystemInDarkTheme()
    }
}

val LocalColorMode = staticCompositionLocalOf { 0 }

val LocalAppSettings = staticCompositionLocalOf<AppSettings?> { null }

val LocalEnableBlur = staticCompositionLocalOf { false }

val LocalEnableProgressiveBlur = staticCompositionLocalOf { false }

val LocalEnableFloatingBottomBar = staticCompositionLocalOf { false }

val LocalEnableFloatingBottomBarBlur = staticCompositionLocalOf { false }

val LocalEnableNavigationBadge = staticCompositionLocalOf { true }

val LocalModuleDescriptionMaxLines = staticCompositionLocalOf { 4 }

val LocalBackgroundImagePath = staticCompositionLocalOf { "" }

val LocalAppBackgroundBackdrop = staticCompositionLocalOf<LayerBackdrop?> { null }

val LocalCardBackgroundAlpha = staticCompositionLocalOf { 0.6f }

@Composable
fun backgroundAwareCardColors(
    color: androidx.compose.ui.graphics.Color = top.yukonga.miuix.kmp.theme.MiuixTheme.colorScheme.surfaceContainer,
    contentColor: androidx.compose.ui.graphics.Color = top.yukonga.miuix.kmp.theme.MiuixTheme.colorScheme.onSurfaceContainer,
    backgroundAlpha: Float = LocalCardBackgroundAlpha.current,
): top.yukonga.miuix.kmp.basic.CardColors {
    val adjusted = if (LocalBackgroundImagePath.current.isNotEmpty()) {
        color.copy(alpha = backgroundAlpha)
    } else {
        color
    }
    return top.yukonga.miuix.kmp.basic.CardDefaults.defaultColors(
        color = adjusted,
        contentColor = contentColor,
    )
}

@Composable
fun backgroundAwareColor(
    color: androidx.compose.ui.graphics.Color,
    backgroundAlpha: Float = LocalCardBackgroundAlpha.current,
): androidx.compose.ui.graphics.Color {
    return if (LocalBackgroundImagePath.current.isNotEmpty()) {
        color.copy(alpha = backgroundAlpha)
    } else {
        color
    }
}
