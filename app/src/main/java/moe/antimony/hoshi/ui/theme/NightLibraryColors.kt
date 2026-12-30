package moe.antimony.hoshi.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color

internal val StarGold = Color(0xFFF2C14E)
internal val OnStarGold = Color(0xFF1B1406)

/** Gold is unreadable as text on a light page, so the day palette writes with this darker ink. */
internal val StarGoldInk = Color(0xFF7A5200)

internal val NightLibraryColors: ColorScheme = darkColorScheme(
    primary = StarGold,
    onPrimary = OnStarGold,
    primaryContainer = Color(0xFF463F2B),
    onPrimaryContainer = Color(0xFFF8DD97),
    inversePrimary = StarGoldInk,
    secondary = Color(0xFFD9C79A),
    onSecondary = Color(0xFF3A2F10),
    secondaryContainer = Color(0xFF463F2B),
    onSecondaryContainer = Color(0xFFF8DD97),
    tertiary = Color(0xFFA9C4E8),
    onTertiary = Color(0xFF14304D),
    tertiaryContainer = Color(0xFF24374D),
    onTertiaryContainer = Color(0xFFD3E3F8),
    background = Color(0xFF0E1014),
    onBackground = Color(0xFFECEDEF),
    surface = Color(0xFF0E1014),
    onSurface = Color(0xFFECEDEF),
    surfaceVariant = Color(0xFF1F242D),
    onSurfaceVariant = Color(0xFFA6ADB8),
    surfaceTint = Color.Transparent,
    inverseSurface = Color(0xFFECEDEF),
    inverseOnSurface = Color(0xFF16181D),
    error = Color(0xFFFFB4AB),
    onError = Color(0xFF690005),
    errorContainer = Color(0xFF93000A),
    onErrorContainer = Color(0xFFFFDAD6),
    outline = Color(0xFF747C89),
    outlineVariant = Color(0xFF2A303A),
    scrim = Color(0xFF040507),
    surfaceBright = Color(0xFF2A303A),
    surfaceDim = Color(0xFF0E1014),
    surfaceContainerLowest = Color(0xFF0A0C0F),
    surfaceContainerLow = Color(0xFF161A21),
    surfaceContainer = Color(0xFF1B2028),
    surfaceContainerHigh = Color(0xFF1F242D),
    surfaceContainerHighest = Color(0xFF2A303A),
)

internal val DayLibraryColors: ColorScheme = lightColorScheme(
    primary = StarGoldInk,
    onPrimary = Color.White,
    primaryContainer = StarGold,
    onPrimaryContainer = OnStarGold,
    inversePrimary = StarGold,
    secondary = Color(0xFF6A5C3A),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFFBE7B5),
    onSecondaryContainer = Color(0xFF2B1D00),
    tertiary = Color(0xFF3B5F88),
    onTertiary = Color.White,
    tertiaryContainer = Color(0xFFD6E4F6),
    onTertiaryContainer = Color(0xFF0B2A48),
    background = Color(0xFFF5F4F0),
    onBackground = Color(0xFF16181D),
    surface = Color(0xFFF5F4F0),
    onSurface = Color(0xFF16181D),
    surfaceVariant = Color(0xFFECEBE6),
    onSurfaceVariant = Color(0xFF545A64),
    surfaceTint = Color.Transparent,
    inverseSurface = Color(0xFF16181D),
    inverseOnSurface = Color(0xFFECEDEF),
    error = Color(0xFFBA1A1A),
    onError = Color.White,
    errorContainer = Color(0xFFFFDAD6),
    onErrorContainer = Color(0xFF410002),
    outline = Color(0xFF747A84),
    outlineVariant = Color(0xFFDFDDD6),
    scrim = Color(0xFF040507),
    surfaceBright = Color.White,
    surfaceDim = Color(0xFFDFDDD6),
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = Color(0xFFF5F4F0),
    surfaceContainer = Color(0xFFECEBE6),
    surfaceContainerHigh = Color(0xFFE7E5DF),
    surfaceContainerHighest = Color(0xFFDFDDD6),
)

/** Colors for the few places that carry the star accent: main actions, progress and the star itself. */
@Immutable
data class HoshiAccentRoles(val fill: Color, val onFill: Color, val ink: Color)

internal fun hoshiAccentRoles(colors: ColorScheme): HoshiAccentRoles =
    // Only the day palette separates its gold fill from the readable ink.
    if (colors.primary == StarGoldInk) HoshiAccentRoles(StarGold, OnStarGold, StarGoldInk)
    else HoshiAccentRoles(colors.primary, colors.onPrimary, colors.primary)

val hoshiAccent: HoshiAccentRoles
    @Composable get() = hoshiAccentRoles(MaterialTheme.colorScheme)
