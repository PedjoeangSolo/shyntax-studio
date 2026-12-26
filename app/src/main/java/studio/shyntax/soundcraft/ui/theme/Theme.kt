package studio.shyntax.soundcraft.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color

/**
 * FL Studio Mobile-inspired dark graphite & signature FL Orange studio palette.
 */
object StudioColors {
    val BgCanvas = Color(0xFF171A1F)
    val BgPanel = Color(0xFF20242B)
    val BgSurface = Color(0xFF272C35)
    val BgElevated = Color(0xFF303641)
    val BgControl = Color(0xFF2B313B)
    val Border = Color(0xFF3A414E)
    val BorderLight = Color(0xFF4F5869)

    val TextPrimary = Color(0xFFF3F5F8)
    val TextSecondary = Color(0xFFB1B8C5)
    val TextMuted = Color(0xFF778091)

    // FL Studio signature accents
    val FlOrange = Color(0xFFFF8A2B)
    val FlOrangeDark = Color(0xFFD96410)
    val FlStepSlate = Color(0xFF383F4B)
    val FlStepMaroon = Color(0xFF4F2E37)

    val NeonCyan = Color(0xFF38BDF8)
    val NeonBlue = Color(0xFF3B82F6)
    val NeonIndigo = Color(0xFF6366F1)
    val NeonViolet = Color(0xFFFF8A2B) // Primary FL Orange highlight
    val NeonMagenta = Color(0xFFEC4899)

    val Teal = Color(0xFF34D399)
    val TealDark = Color(0xFF059669)
    val PlayGreen = Color(0xFF34D399)
    val RecordRed = Color(0xFFEF4444)
    val SoloAmber = Color(0xFFFF8A2B)
    val MuteBlue = Color(0xFF38BDF8)
    val MeterGreen = Color(0xFF34D399)
    val MeterYellow = Color(0xFFFBBF24)
    val MeterRed = Color(0xFFEF4444)

    val PrimaryGradient = Brush.horizontalGradient(
        listOf(Color(0xFFFF8A2B), Color(0xFFFF6B35))
    )

    val SmartToolBorderGradient = Brush.horizontalGradient(
        listOf(Color(0xFFFF8A2B), Color(0xFFFBBF24))
    )

    val PanelTopGlow = Brush.horizontalGradient(
        listOf(
            Color.Transparent,
            Color(0xFFFF8A2B).copy(alpha = 0.7f),
            Color(0xFF34D399).copy(alpha = 0.5f),
            Color.Transparent
        )
    )
}

private val StudioColorScheme = darkColorScheme(
    primary = StudioColors.FlOrange,
    onPrimary = Color(0xFF1A0D02),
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
