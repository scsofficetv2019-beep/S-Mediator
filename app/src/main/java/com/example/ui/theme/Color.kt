package com.example.ui.theme

import androidx.compose.ui.graphics.Color

enum class AppThemeId(
    val displayName: String,
    val isDark: Boolean,
    val previewPrimary: Color,
    val previewBg: Color,
    val previewSecondary: Color
) {
    OBSIDIAN_GOLD("Obsidian Gold", true, Color(0xFFF0C36D), Color(0xFF0B0D13), Color(0xFF38BDF8)),
    MIDNIGHT_COBALT("Sapphire Night", true, Color(0xFF5CA9FF), Color(0xFF090F1A), Color(0xFF2DD4BF)),
    AURORA_VIOLET("Aurora Velvet", true, Color(0xFFB692FF), Color(0xFF0F0B1A), Color(0xFFFB7185)),
    EMERALD_STUDIO("Nordic Jade", true, Color(0xFF34D399), Color(0xFF081412), Color(0xFF60A5FA)),
    CRIMSON_CINEMA("Cinema Ruby", true, Color(0xFFFB5070), Color(0xFF130A0E), Color(0xFFFBBF24)),
    CRISP_DAYLIGHT("Frost Azure", false, Color(0xFF1D4ED8), Color(0xFFF5F8FC), Color(0xFF0D9488)),
    WARM_SUNSET("Ivory Terracotta", false, Color(0xFFD9531E), Color(0xFFFCF8F3), Color(0xFF0F766E)),
    ROYAL_AMETHYST("Blossom Plum", false, Color(0xFFBE185D), Color(0xFFFDF7FA), Color(0xFF7C3AED))
}

val ObsidianBg = Color(0xFF0B0D13)
val ObsidianSurface = Color(0xFF141822)
val ObsidianSurfaceHigh = Color(0xFF1C2230)
val ObsidianSurfaceHighest = Color(0xFF252D3F)
val ObsidianOutline = Color(0xFF313B52)

val CobaltPrimary = Color(0xFF5CA9FF)
val CyanAccent = Color(0xFF38BDF8)
val TealSuccess = Color(0xFF10B981)
val AmberWarn = Color(0xFFF59E0B)
val CoralError = Color(0xFFEF4444)

val TextLight = Color(0xFFF3F4F6)
val TextMuted = Color(0xFF9CA3AF)
