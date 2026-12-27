package studio.shyntax.soundcraft.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color

/**
 * Shyntax ink, sea glass and lilac palette.
 */
object StudioColors {
    val BgCanvas = Color(0xFF101124)
    val BgPanel = Color(0xFF191B34)
    val BgSurface = Color(0xFF212442)
    val BgElevated = Color(0xFF323659)
    val BgControl = Color(0xFF2B2E4E)
    val Border = Color(0xFF3C4063)
    val BorderLight = Color(0xFF555B82)

    val TextPrimary = Color(0xFFF3F5F8)
    val TextSecondary = Color(0xFFB1B8C5)
    val TextMuted = Color(0xFFA1A6C4)

    // Studio accents
    val Accent = Color(0xFF74E6D1)
    val AccentDark = Color(0xFF37988E)

    val NeonCyan = Color(0xFF38BDF8)
    val NeonBlue = Color(0xFF3B82F6)
    val NeonIndigo = Color(0xFF6366F1)
    val NeonViolet = Color(0xFFBEA6FF)
    val NeonMagenta = Color(0xFFEC4899)

    val Teal = Color(0xFF74E6D1)
    val TealDark = Color(0xFF059669)
    val PlayGreen = Color(0xFF74E6D1)
    val RecordRed = Color(0xFFEF4444)
    val SoloAmber = Color(0xFFFFCA86)
    val MuteBlue = Color(0xFF38BDF8)
    val MeterGreen = Color(0xFF74E6D1)
    val MeterYellow = Color(0xFFFBBF24)
    val MeterRed = Color(0xFFEF4444)

    val PrimaryGradient = Brush.horizontalGradient(
        listOf(Color(0xFF74E6D1), Color(0xFFEB92BF))
    )

    val SmartToolBorderGradient = Brush.horizontalGradient(
        listOf(Color(0xFF74E6D1), Color(0xFFFBBF24))
    )

    val PanelTopGlow = Brush.horizontalGradient(
        listOf(
            Color.Transparent,
            Color(0xFF74E6D1).copy(alpha = 0.7f),
            Color(0xFF74E6D1).copy(alpha = 0.5f),
            Color.Transparent
        )
    )
}

private val StudioColorScheme = darkColorScheme(
    primary = StudioColors.Accent,
    onPrimary = Color(0xFF101124),
    secondary = StudioColors.PlayGreen,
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
