package com.gukashare.pajlog.ui

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalContext
import com.gukashare.pajlog.data.AppSettingsStore

/** 主题色种子：primary / secondary + 中性色。所有卡片、按钮、选中态跟随 MaterialTheme。 */
data class ThemeSeed(
    val key: String,
    val label: String,
    val swatch: Color,
    val primaryLight: Color,
    val primaryDark: Color,
    val secondaryLight: Color,
    val secondaryDark: Color,
    val bgLight: Color,
    val bgDark: Color,
    val surfaceLight: Color,
    val surfaceDark: Color,
    val variantLight: Color,
    val variantDark: Color,
    val outlineLight: Color,
    val outlineDark: Color,
) {
    val light: ColorScheme by lazy { lightScheme() }
    val dark: ColorScheme by lazy { darkScheme() }

    private fun lightScheme(): ColorScheme {
        val primary = primaryLight
        val secondary = secondaryLight
        val surface = surfaceLight
        val variant = variantLight
        val onBg = Color(0xFF191C1A)
        val onVariant = Color(0xFF424945)
        return lightColorScheme(
            primary = primary,
            onPrimary = Color.White,
            primaryContainer = lerp(primary, Color.White, 0.82f),
            onPrimaryContainer = lerp(primary, Color.Black, 0.55f),
            secondary = secondary,
            onSecondary = Color.White,
            secondaryContainer = lerp(secondary, Color.White, 0.80f),
            onSecondaryContainer = lerp(secondary, Color.Black, 0.55f),
            background = bgLight,
            onBackground = onBg,
            surface = surface,
            onSurface = onBg,
            surfaceVariant = variant,
            onSurfaceVariant = onVariant,
            surfaceTint = primary,
            outline = outlineLight,
            outlineVariant = lerp(outlineLight, variant, 0.55f),
            error = Color(0xFFB3261E),
            onError = Color.White,
            errorContainer = Color(0xFFFFDAD6),
            onErrorContainer = Color(0xFF410002),
            surfaceContainerLowest = surface,
            surfaceContainerLow = lerp(surface, primary, 0.035f),
            surfaceContainer = lerp(surface, primary, 0.065f),
            surfaceContainerHigh = lerp(surface, primary, 0.10f),
            surfaceContainerHighest = lerp(surface, primary, 0.135f),
        )
    }

    private fun darkScheme(): ColorScheme {
        val primary = primaryDark
        val secondary = secondaryDark
        val surface = surfaceDark
        val variant = variantDark
        val onBg = Color(0xFFE2E3DF)
        val onVariant = Color(0xFFC2C9C4)
        return darkColorScheme(
            primary = primary,
            onPrimary = lerp(primary, Color.Black, 0.72f),
            primaryContainer = lerp(primary, Color(0xFF0B0F0D), 0.66f),
            onPrimaryContainer = lerp(primary, Color.White, 0.72f),
            secondary = secondary,
            onSecondary = lerp(secondary, Color.Black, 0.72f),
            secondaryContainer = lerp(secondary, Color(0xFF0D0B08), 0.64f),
            onSecondaryContainer = lerp(secondary, Color.White, 0.70f),
            background = bgDark,
            onBackground = onBg,
            surface = surface,
            onSurface = onBg,
            surfaceVariant = variant,
            onSurfaceVariant = onVariant,
            surfaceTint = primary,
            outline = outlineDark,
            outlineVariant = lerp(outlineDark, variant, 0.50f),
            error = Color(0xFFFFB4AB),
            onError = Color(0xFF690005),
            errorContainer = Color(0xFF93000A),
            onErrorContainer = Color(0xFFFFDAD6),
            surfaceContainerLowest = lerp(surface, Color.Black, 0.20f),
            surfaceContainerLow = lerp(surface, primary, 0.035f),
            surfaceContainer = lerp(surface, primary, 0.065f),
            surfaceContainerHigh = lerp(surface, primary, 0.10f),
            surfaceContainerHighest = lerp(surface, primary, 0.145f),
        )
    }
}

val ThemeSeeds: List<ThemeSeed> = listOf(
    ThemeSeed(
        key = "jade", label = "松绿", swatch = Color(0xFF1F5C52),
        primaryLight = Color(0xFF1F5C52), primaryDark = Color(0xFF93D4C5),
        secondaryLight = Color(0xFF8A5B12), secondaryDark = Color(0xFFF2BE6A),
        bgLight = Color(0xFFF7F8F6), bgDark = Color(0xFF111513),
        surfaceLight = Color(0xFFFFFFFF), surfaceDark = Color(0xFF171D1A),
        variantLight = Color(0xFFE9EFEB), variantDark = Color(0xFF232C27),
        outlineLight = Color(0xFF8B9A93), outlineDark = Color(0xFF8DA099),
    ),
    ThemeSeed(
        key = "amber", label = "金桂", swatch = Color(0xFF8A5B12),
        primaryLight = Color(0xFF8A5B12), primaryDark = Color(0xFFF2BE6A),
        secondaryLight = Color(0xFF4F6B5A), secondaryDark = Color(0xFFA8D5BA),
        bgLight = Color(0xFFFBF8F1), bgDark = Color(0xFF16130F),
        surfaceLight = Color(0xFFFFFCF7), surfaceDark = Color(0xFF1E1A14),
        variantLight = Color(0xFFF1E8D8), variantDark = Color(0xFF2E271D),
        outlineLight = Color(0xFF98836B), outlineDark = Color(0xFFA69580),
    ),
    ThemeSeed(
        key = "blue", label = "湖蓝", swatch = Color(0xFF1F5F8F),
        primaryLight = Color(0xFF1F5F8F), primaryDark = Color(0xFF8CC7F2),
        secondaryLight = Color(0xFF7A5C14), secondaryDark = Color(0xFFE8BC68),
        bgLight = Color(0xFFF5F8FA), bgDark = Color(0xFF0E151B),
        surfaceLight = Color(0xFFFFFFFF), surfaceDark = Color(0xFF141D24),
        variantLight = Color(0xFFE4EDF2), variantDark = Color(0xFF22303A),
        outlineLight = Color(0xFF81929E), outlineDark = Color(0xFF8DA0AE),
    ),
    ThemeSeed(
        key = "red", label = "绯红", swatch = Color(0xFF9C3D3D),
        primaryLight = Color(0xFF9C3D3D), primaryDark = Color(0xFFFFB4AB),
        secondaryLight = Color(0xFF7A5A12), secondaryDark = Color(0xFFE7BE6B),
        bgLight = Color(0xFFFBF6F4), bgDark = Color(0xFF191111),
        surfaceLight = Color(0xFFFFFFFF), surfaceDark = Color(0xFF211817),
        variantLight = Color(0xFFF2E7E3), variantDark = Color(0xFF322624),
        outlineLight = Color(0xFF9B8580), outlineDark = Color(0xFFA9918B),
    ),
    ThemeSeed(
        key = "purple", label = "紫藤", swatch = Color(0xFF6B4EA0),
        primaryLight = Color(0xFF6B4EA0), primaryDark = Color(0xFFD0BCFF),
        secondaryLight = Color(0xFF7A5C14), secondaryDark = Color(0xFFE7C16D),
        bgLight = Color(0xFFF8F6FB), bgDark = Color(0xFF141118),
        surfaceLight = Color(0xFFFFFFFF), surfaceDark = Color(0xFF1C1821),
        variantLight = Color(0xFFECE6F4), variantDark = Color(0xFF2C2633),
        outlineLight = Color(0xFF8E8699), outlineDark = Color(0xFF978FA3),
    ),
    ThemeSeed(
        key = "sakura", label = "樱花", swatch = Color(0xFFA33A63),
        primaryLight = Color(0xFFA33A63), primaryDark = Color(0xFFFFB0C9),
        secondaryLight = Color(0xFF6B5D1A), secondaryDark = Color(0xFFDCC46A),
        bgLight = Color(0xFFFBF7F8), bgDark = Color(0xFF1A1115),
        surfaceLight = Color(0xFFFFFFFF), surfaceDark = Color(0xFF23171D),
        variantLight = Color(0xFFF2E5EA), variantDark = Color(0xFF35232C),
        outlineLight = Color(0xFF9B8490), outlineDark = Color(0xFFA98D9C),
    ),
)

fun themeSeedByKey(key: String): ThemeSeed = ThemeSeeds.firstOrNull { it.key == key } ?: ThemeSeeds.first()

/**
 * 主题入口：
 *   * 默认按系统深色/浅色 + 设置里的主题色种子生成完整 Material3 配色；
 *   * 打开「Material3 动态取色」且系统 >= Android 12 时，改用系统壁纸的 dynamic color。
 */
@Composable
fun PajLogTheme(content: @Composable () -> Unit) {
    val dark = isSystemInDarkTheme()
    val ctx = LocalContext.current
    val settings = AppSettingsStore.state
    val scheme = if (settings.materialYou && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        if (dark) dynamicDarkColorScheme(ctx) else dynamicLightColorScheme(ctx)
    } else {
        val seed = themeSeedByKey(settings.themeKey)
        if (dark) seed.dark else seed.light
    }
    MaterialTheme(colorScheme = scheme, content = content)
}
