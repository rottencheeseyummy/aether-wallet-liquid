package com.aether.wallet.ui.theme

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import com.aether.wallet.domain.model.ThemeMode

@Immutable
data class AetherPalette(
    val isDark: Boolean,
    val background: Color,
    val backgroundSecondary: Color,
    val auraPrimary: Color,
    val auraSecondary: Color,
    val glassFillTop: Color,
    val glassFillBottom: Color,
    val glassElevatedTop: Color,
    val glassElevatedBottom: Color,
    val glassBorderTop: Color,
    val glassBorderBottom: Color,
    val glassSpecHighlight: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val textMuted: Color,
    val accent: Color,
    val accentSoft: Color,
    val positive: Color,
    val negative: Color,
    val warning: Color,
    val pillPrimaryBg: Color,
    val pillPrimaryText: Color,
    val divider: Color
)

val ObsidianGlassPalette = AetherPalette(
    isDark = true,
    background = Color(0xFF07090F),
    backgroundSecondary = Color(0xFF0D111C),
    auraPrimary = Color(0x2460A5FA),
    auraSecondary = Color(0x1CA78BFA),
    glassFillTop = Color(0x18FFFFFF),
    glassFillBottom = Color(0x08FFFFFF),
    glassElevatedTop = Color(0x24FFFFFF),
    glassElevatedBottom = Color(0x0EFFFFFF),
    glassBorderTop = Color(0x45FFFFFF),
    glassBorderBottom = Color(0x10FFFFFF),
    glassSpecHighlight = Color(0x28FFFFFF),
    textPrimary = Color(0xFFF8FAFC),
    textSecondary = Color(0xFFA8B3C7),
    textMuted = Color(0xFF6B768C),
    accent = Color(0xFF8BD3FF),
    accentSoft = Color(0x228BD3FF),
    positive = Color(0xFF5EEAD4),
    negative = Color(0xFFFB7185),
    warning = Color(0xFFFCD34D),
    pillPrimaryBg = Color(0xFFF1F5F9),
    pillPrimaryText = Color(0xFF090D16),
    divider = Color(0x18FFFFFF)
)

val PearlGlassPalette = AetherPalette(
    isDark = false,
    background = Color(0xFFF1F5FA),
    backgroundSecondary = Color(0xFFE6EDF6),
    auraPrimary = Color(0x2E38BDF8),
    auraSecondary = Color(0x22818CF8),
    glassFillTop = Color(0xD6FFFFFF),
    glassFillBottom = Color(0x96FFFFFF),
    glassElevatedTop = Color(0xEBFFFFFF),
    glassElevatedBottom = Color(0xBDFFFFFF),
    glassBorderTop = Color(0xFFFFFFFF),
    glassBorderBottom = Color(0x1F0F172A),
    glassSpecHighlight = Color(0x88FFFFFF),
    textPrimary = Color(0xFF0B1220),
    textSecondary = Color(0xFF475569),
    textMuted = Color(0xFF7B8798),
    accent = Color(0xFF0284C7),
    accentSoft = Color(0x1F0284C7),
    positive = Color(0xFF0D9488),
    negative = Color(0xFFE11D48),
    warning = Color(0xFFD97706),
    pillPrimaryBg = Color(0xFF0B1220),
    pillPrimaryText = Color(0xFFF8FAFC),
    divider = Color(0x140F172A)
)

val LocalAetherPalette = staticCompositionLocalOf { ObsidianGlassPalette }

@Composable
fun AetherTheme(
    mode: ThemeMode,
    content: @Composable () -> Unit
) {
    val palette = if (mode == ThemeMode.OBSIDIAN_GLASS) ObsidianGlassPalette else PearlGlassPalette
    CompositionLocalProvider(LocalAetherPalette provides palette) {
        content()
    }
}
