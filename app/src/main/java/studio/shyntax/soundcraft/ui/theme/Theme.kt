package studio.shyntax.soundcraft.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

object StudioColors {
    val BgCanvas = Color(0xFF111317)
    val BgPanel = Color(0xFF181B21)
    val BgSurface = Color(0xFF1F232B)
    val BgElevated = Color(0xFF272C36)
    val BgControl = Color(0xFF2F3542)
    val Border = Color(0xFF333946)
    val BorderLight = Color(0xFF434B5C)

    val TextPrimary = Color(0xFFEAECEF)
    val TextSecondary = Color(0xFFA0A8B8)
    val TextMuted = Color(0xFF6B7280)

    val Teal = Color(0xFF2BB6A3)
    val TealDark = Color(0xFF1B7D70)
    val PlayGreen = Color(0xFF22C55E)
    val RecordRed = Color(0xFFE5484D)
    val SoloAmber = Color(0xFFF5A623)
    val MuteBlue = Color(0xFF4A90E2)
    val MeterGreen = Color(0xFF34D399)
    val MeterYellow = Color(0xFFFBBF24)
    val MeterRed = Color(0xFFEF4444)
}

private val StudioColorScheme = darkColorScheme(
    primary = StudioColors.Teal,
    onPrimary = Color(0xFF062621),
    secondary = StudioColors.SoloAmber,
    background = StudioColors.BgCanvas,
    onBackground = StudioColors.TextPrimary,
    surface = StudioColors.BgPanel,
    onSurface = StudioColors.TextPrimary,
    surfaceVariant = StudioColors.BgSurface,
    onSurfaceVariant = StudioColors.TextSecondary,
    error = StudioColors.RecordRed,
    outline = StudioColors.Border
)

@Composable
fun SoundCraftTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = StudioColorScheme,
        content = content
    )
}
