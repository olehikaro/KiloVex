package dev.oleghikaro.kilovex.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

object KiloColors {
    val AmoledBlack = Color(0xFF000000)
    val Surface = Color(0xFF0B0D12)
    val Card = Color(0xFF12151E)
    val CardElevated = Color(0xFF1A1F2B)
    val Hairline = Color(0x14FFFFFF) // whisper-thin 8% white
    val Border = Color(0xFF202634)

    val Crimson = Color(0xFFFF3B5C)
    val Ember = Color(0xFFFF8A00)
    val Amber = Color(0xFFFFC107)
    val Mint = Color(0xFF00E676)
    val Sky = Color(0xFF40C4FF)
    val Violet = Color(0xFFB388FF)

    val TextPrimary = Color(0xFFF4F6FA)
    val TextSecondary = Color(0xFF99A3B5)
    val TextMuted = Color(0xFF606B80)

    val MuscleIdle = Color(0xFF1E2431)
    val MuscleOutline = Color(0xFF313A4D)
    val BodySilhouette = Color(0xFF10141C)

    val SectionCaps = TextStyle(
        fontSize = 11.sp,
        fontWeight = FontWeight.SemiBold,
        letterSpacing = 1.0.sp,
        color = TextMuted
    )
}

private val KiloDarkColorScheme = darkColorScheme(
    primary = KiloColors.Crimson,
    onPrimary = Color.White,
    primaryContainer = Color(0xFF3A121C),
    onPrimaryContainer = Color(0xFFFFD9DF),
    secondary = KiloColors.TextPrimary,
    onSecondary = Color.Black,
    // Sleek graphite + white for FilterChip selected state (no muddy brown!)
    secondaryContainer = Color(0xFF232836),
    onSecondaryContainer = Color(0xFFF4F6FA),
    tertiary = KiloColors.Mint,
    onTertiary = Color.Black,
    background = KiloColors.AmoledBlack,
    onBackground = KiloColors.TextPrimary,
    surface = KiloColors.Surface,
    onSurface = KiloColors.TextPrimary,
    surfaceVariant = KiloColors.Card,
    onSurfaceVariant = KiloColors.TextSecondary,
    outline = KiloColors.Border,
    outlineVariant = KiloColors.Hairline,
    error = Color(0xFFFF5252),
    onError = Color.White
)

private val KiloTypography = Typography(
    headlineMedium = TextStyle(
        fontSize = 28.sp,
        fontWeight = FontWeight.Bold,
        letterSpacing = (-0.5).sp,
        color = KiloColors.TextPrimary
    ),
    titleLarge = TextStyle(
        fontSize = 21.sp,
        fontWeight = FontWeight.Bold,
        letterSpacing = (-0.3).sp,
        color = KiloColors.TextPrimary
    ),
    titleMedium = TextStyle(
        fontSize = 16.sp,
        fontWeight = FontWeight.SemiBold,
        letterSpacing = (-0.1).sp,
        color = KiloColors.TextPrimary
    ),
    bodyLarge = TextStyle(fontSize = 15.sp, fontWeight = FontWeight.Normal, color = KiloColors.TextPrimary),
    bodyMedium = TextStyle(fontSize = 13.sp, fontWeight = FontWeight.Normal, color = KiloColors.TextSecondary),
    labelLarge = TextStyle(fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = KiloColors.TextPrimary),
    labelSmall = TextStyle(fontSize = 11.sp, fontWeight = FontWeight.Medium, color = KiloColors.TextMuted)
)

@Composable
fun KiloVexTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = KiloDarkColorScheme,
        typography = KiloTypography,
        content = content
    )
}
