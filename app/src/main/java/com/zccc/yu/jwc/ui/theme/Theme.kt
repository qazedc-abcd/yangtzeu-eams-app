package com.zccc.yu.jwc.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.unit.dp

enum class AppPalette(
    val label: String,
    val primary: Color,
    val tint: Color,
    val nightPrimary: Color,
    val courses: List<Pair<Color, Color>>,
) {
    Sky("晴空", Color(0xFF375DE5), Color(0xFFEFF4FF), Color(0xFFA3C1FF), listOf(
        Color(0xFFDFE9FF) to Color(0xFF22489C),
        Color(0xFFEEE6FF) to Color(0xFF63389A),
        Color(0xFFFFEBDA) to Color(0xFF92471B),
        Color(0xFFDAF3EF) to Color(0xFF146457),
        Color(0xFFFCE3EC) to Color(0xFF9A355C),
        Color(0xFFFFF2C7) to Color(0xFF835410),
    )),
    Ink("雾灰", Color(0xFF293853), Color(0xFFEDF1F6), Color(0xFFB9CCE8), listOf(
        Color(0xFFE0E8F2) to Color(0xFF263D5F),
        Color(0xFFEEEDF4) to Color(0xFF49455E),
        Color(0xFFF1EDE6) to Color(0xFF5C4936),
        Color(0xFFE4EDEB) to Color(0xFF2D514B),
        Color(0xFFEFE6E6) to Color(0xFF69444B),
        Color(0xFFF1EFDF) to Color(0xFF59512A),
    )),
    Peach("杏桃", Color(0xFFB44437), Color(0xFFFFF1E9), Color(0xFFFFB59F), listOf(
        Color(0xFFFFDDD1) to Color(0xFF93332C),
        Color(0xFFFFEEC1) to Color(0xFF754B16),
        Color(0xFFF7E0ED) to Color(0xFF843464),
        Color(0xFFE5EFCE) to Color(0xFF3F6128),
        Color(0xFFDFE6FE) to Color(0xFF35499A),
        Color(0xFFF3E5FF) to Color(0xFF623D87),
    )),
}

private val LocalCourses = staticCompositionLocalOf { AppPalette.Ink.courses }

@Composable
fun courseColor(index: Int): Pair<Color, Color> {
    val colors = LocalCourses.current
    return colors[Math.floorMod(index, colors.size)]
}

private val AppShapes = Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(8.dp),
    medium = RoundedCornerShape(12.dp),
    large = RoundedCornerShape(16.dp),
    extraLarge = RoundedCornerShape(24.dp),
)

@Composable
fun YuTheme(palette: AppPalette = AppPalette.Ink, content: @Composable () -> Unit) {
    val dark = isSystemInDarkTheme()
    val scheme = remember(palette, dark) {
        val accent = if (dark) palette.nightPrimary else palette.primary
        val surface = if (dark) Color(0xFF111318) else Color.White
        val container = if (dark) lerp(surface, accent, 0.23f) else palette.tint
        val onAccent = if (dark) surface else Color.White
        val base = if (dark) darkColorScheme() else lightColorScheme()
        base.copy(
            primary = accent, onPrimary = onAccent,
            primaryContainer = container, onPrimaryContainer = accent,
            secondary = accent, onSecondary = onAccent,
            secondaryContainer = container, onSecondaryContainer = accent,
            tertiary = accent, onTertiary = onAccent,
            tertiaryContainer = container, onTertiaryContainer = accent,
            surfaceTint = accent, background = surface, surface = surface,
            onSurface = if (dark) Color(0xFFE9ECF2) else Color(0xFF19233B),
            surfaceContainerLowest = if (dark) Color(0xFF0C0E13) else Color.White,
            surfaceContainerLow = if (dark) Color(0xFF191C20) else Color(0xFFF4F6FA),
            surfaceContainer = if (dark) Color(0xFF1D2024) else Color(0xFFECEEF2),
            surfaceContainerHigh = if (dark) Color(0xFF282A2F) else Color(0xFFE6E8EC),
            surfaceContainerHighest = if (dark) Color(0xFF33353A) else Color(0xFFE0E2E7),
        )
    }
    val courses = remember(palette, dark) {
        if (dark) palette.courses.map { (bg, fg) -> lerp(scheme.surface, fg, 0.55f) to bg }
        else palette.courses
    }
    CompositionLocalProvider(LocalCourses provides courses) {
        MaterialTheme(colorScheme = scheme, shapes = AppShapes, content = content)
    }
}
