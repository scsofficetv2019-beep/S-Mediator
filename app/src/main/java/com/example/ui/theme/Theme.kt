package com.example.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val ObsidianGoldScheme = darkColorScheme(
    primary = Color(0xFFF0C36D),
    onPrimary = Color(0xFF291D04),
    primaryContainer = Color(0xFF3D2E10),
    onPrimaryContainer = Color(0xFFFFEAB8),
    secondary = Color(0xFF38BDF8),
    onSecondary = Color(0xFF062538),
    secondaryContainer = Color(0xFF182030),
    onSecondaryContainer = Color(0xFFE6EBF5),
    tertiary = Color(0xFF34D399),
    onTertiary = Color(0xFF022C22),
    background = Color(0xFF0B0D13),
    onBackground = Color(0xFFF3F4F6),
    surface = Color(0xFF12151E),
    onSurface = Color(0xFFF3F4F6),
    surfaceVariant = Color(0xFF1B202E),
    onSurfaceVariant = Color(0xFF9CA3AF),
    surfaceContainerLow = Color(0xFF12151E),
    surfaceContainer = Color(0xFF171B26),
    surfaceContainerHigh = Color(0xFF202636),
    surfaceContainerHighest = Color(0xFF2A3246),
    outline = Color(0xFF313A50),
    outlineVariant = Color(0xFF252C3D),
    error = Color(0xFFF87171),
    onError = Color(0xFF3B0909)
)

private val SapphireNightScheme = darkColorScheme(
    primary = Color(0xFF5CA9FF),
    onPrimary = Color(0xFF042244),
    primaryContainer = Color(0xFF123663),
    onPrimaryContainer = Color(0xFFDCEBFF),
    secondary = Color(0xFF2DD4BF),
    onSecondary = Color(0xFF032924),
    secondaryContainer = Color(0xFF162338),
    onSecondaryContainer = Color(0xFFE2ECF8),
    tertiary = Color(0xFFA78BFA),
    onTertiary = Color(0xFF1F1047),
    background = Color(0xFF090F1A),
    onBackground = Color(0xFFF1F5F9),
    surface = Color(0xFF101828),
    onSurface = Color(0xFFF1F5F9),
    surfaceVariant = Color(0xFF18243A),
    onSurfaceVariant = Color(0xFF94A3B8),
    surfaceContainerLow = Color(0xFF101828),
    surfaceContainer = Color(0xFF152033),
    surfaceContainerHigh = Color(0xFF1E2D45),
    surfaceContainerHighest = Color(0xFF273957),
    outline = Color(0xFF2F4263),
    outlineVariant = Color(0xFF22304A),
    error = Color(0xFFF87171),
    onError = Color.Black
)

private val AuroraVioletScheme = darkColorScheme(
    primary = Color(0xFFB692FF),
    onPrimary = Color(0xFF290F5E),
    primaryContainer = Color(0xFF422282),
    onPrimaryContainer = Color(0xFFEDE4FF),
    secondary = Color(0xFFFB7185),
    onSecondary = Color(0xFF470815),
    secondaryContainer = Color(0xFF221A36),
    onSecondaryContainer = Color(0xFFF3EEFF),
    tertiary = Color(0xFF38BDF8),
    background = Color(0xFF0F0B1A),
    onBackground = Color(0xFFF5F3FF),
    surface = Color(0xFF161126),
    onSurface = Color(0xFFF5F3FF),
    surfaceVariant = Color(0xFF211A38),
    onSurfaceVariant = Color(0xFFB8AEE0),
    surfaceContainerLow = Color(0xFF161126),
    surfaceContainer = Color(0xFF1E1733),
    surfaceContainerHigh = Color(0xFF282044),
    surfaceContainerHighest = Color(0xFF332956),
    outline = Color(0xFF3E3366),
    outlineVariant = Color(0xFF2C234B),
    error = Color(0xFFFB7185),
    onError = Color.Black
)

private val NordicJadeScheme = darkColorScheme(
    primary = Color(0xFF34D399),
    onPrimary = Color(0xFF022C22),
    primaryContainer = Color(0xFF0A4D3B),
    onPrimaryContainer = Color(0xFFD1FAE5),
    secondary = Color(0xFF60A5FA),
    onSecondary = Color(0xFF06234A),
    secondaryContainer = Color(0xFF122723),
    onSecondaryContainer = Color(0xFFECFDF5),
    tertiary = Color(0xFFFBBF24),
    background = Color(0xFF081412),
    onBackground = Color(0xFFECFDF5),
    surface = Color(0xFF0E1E1B),
    onSurface = Color(0xFFECFDF5),
    surfaceVariant = Color(0xFF152C27),
    onSurfaceVariant = Color(0xFF8CD5BE),
    surfaceContainerLow = Color(0xFF0E1E1B),
    surfaceContainer = Color(0xFF132823),
    surfaceContainerHigh = Color(0xFF1B3630),
    surfaceContainerHighest = Color(0xFF23453D),
    outline = Color(0xFF285046),
    outlineVariant = Color(0xFF1D3B34),
    error = Color(0xFFF87171),
    onError = Color.Black
)

private val CinemaRubyScheme = darkColorScheme(
    primary = Color(0xFFFB5070),
    onPrimary = Color(0xFF3F0413),
    primaryContainer = Color(0xFF661226),
    onPrimaryContainer = Color(0xFFFFDCE3),
    secondary = Color(0xFFFBBF24),
    onSecondary = Color(0xFF382302),
    secondaryContainer = Color(0xFF27151C),
    onSecondaryContainer = Color(0xFFFFEEF2),
    tertiary = Color(0xFF38BDF8),
    background = Color(0xFF130A0E),
    onBackground = Color(0xFFFCF2F5),
    surface = Color(0xFF1B0F15),
    onSurface = Color(0xFFFCF2F5),
    surfaceVariant = Color(0xFF27161E),
    onSurfaceVariant = Color(0xFFCFA8B4),
    surfaceContainerLow = Color(0xFF1B0F15),
    surfaceContainer = Color(0xFF23141B),
    surfaceContainerHigh = Color(0xFF2F1C25),
    surfaceContainerHighest = Color(0xFF3C242F),
    outline = Color(0xFF4A2D3B),
    outlineVariant = Color(0xFF341F29),
    error = Color(0xFFFCA5A5),
    onError = Color.Black
)

private val FrostAzureScheme = lightColorScheme(
    primary = Color(0xFF1D4ED8),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFDBEAFE),
    onPrimaryContainer = Color(0xFF1E3A8A),
    secondary = Color(0xFF0D9488),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFE2E8F0),
    onSecondaryContainer = Color(0xFF0F172A),
    tertiary = Color(0xFF6366F1),
    background = Color(0xFFF5F8FC),
    onBackground = Color(0xFF0F172A),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF0F172A),
    surfaceVariant = Color(0xFFEEF2F8),
    onSurfaceVariant = Color(0xFF475569),
    surfaceContainerLow = Color(0xFFFFFFFF),
    surfaceContainer = Color(0xFFF0F4FA),
    surfaceContainerHigh = Color(0xFFE5ECF6),
    surfaceContainerHighest = Color(0xFFD9E3F0),
    outline = Color(0xFFCBD5E1),
    outlineVariant = Color(0xFFE2E8F0),
    error = Color(0xFFDC2626),
    onError = Color.White
)

private val IvoryTerracottaScheme = lightColorScheme(
    primary = Color(0xFFD9531E),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFFFE4D6),
    onPrimaryContainer = Color(0xFF6C2306),
    secondary = Color(0xFF0F766E),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFEFE6DC),
    onSecondaryContainer = Color(0xFF292524),
    tertiary = Color(0xFFD97706),
    background = Color(0xFFFCF8F3),
    onBackground = Color(0xFF1C1917),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF1C1917),
    surfaceVariant = Color(0xFFF5EDE4),
    onSurfaceVariant = Color(0xFF57534E),
    surfaceContainerLow = Color(0xFFFFFFFF),
    surfaceContainer = Color(0xFFF6EFE7),
    surfaceContainerHigh = Color(0xFFEDE2D6),
    surfaceContainerHighest = Color(0xFFE3D5C5),
    outline = Color(0xFFD6C9BA),
    outlineVariant = Color(0xFFE7DDD1),
    error = Color(0xFFDC2626),
    onError = Color.White
)

private val BlossomPlumScheme = lightColorScheme(
    primary = Color(0xFFBE185D),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFFCE7F3),
    onPrimaryContainer = Color(0xFF700D37),
    secondary = Color(0xFF7C3AED),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFF3E8FF),
    onSecondaryContainer = Color(0xFF3B0764),
    tertiary = Color(0xFF0D9488),
    background = Color(0xFFFDF7FA),
    onBackground = Color(0xFF1F1622),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF1F1622),
    surfaceVariant = Color(0xFFF6ECF2),
    onSurfaceVariant = Color(0xFF5E4C59),
    surfaceContainerLow = Color(0xFFFFFFFF),
    surfaceContainer = Color(0xFFF8EFF4),
    surfaceContainerHigh = Color(0xFFF0E2EA),
    surfaceContainerHighest = Color(0xFFE7D4DF),
    outline = Color(0xFFD8C2CE),
    outlineVariant = Color(0xFFEBDBE4),
    error = Color(0xFFDC2626),
    onError = Color.White
)

@Composable
fun FluxPlayTheme(
    themeId: AppThemeId = AppThemeId.OBSIDIAN_GOLD,
    content: @Composable () -> Unit
) {
    val colorScheme = when (themeId) {
        AppThemeId.OBSIDIAN_GOLD -> ObsidianGoldScheme
        AppThemeId.MIDNIGHT_COBALT -> SapphireNightScheme
        AppThemeId.AURORA_VIOLET -> AuroraVioletScheme
        AppThemeId.EMERALD_STUDIO -> NordicJadeScheme
        AppThemeId.CRIMSON_CINEMA -> CinemaRubyScheme
        AppThemeId.CRISP_DAYLIGHT -> FrostAzureScheme
        AppThemeId.WARM_SUNSET -> IvoryTerracottaScheme
        AppThemeId.ROYAL_AMETHYST -> BlossomPlumScheme
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = FluxTypography,
        content = content
    )
}
