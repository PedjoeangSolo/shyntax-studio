package studio.shyntax.soundcraft.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color

object StudioColors {
    // Deep cyber-indigo / midnight studio surfaces
    val BgCanvas = Color(0xFF0A0B18)
    val BgPanel = Color(0xFF101326)
    val BgSurface = Color(0xFF161A33)
    val BgElevated = Color(0xFF1E2344)
    val BgControl = Color(0xFF1A1F3B)
    val Border = Color(0xFF2B315C)
    val BorderLight = Color(0xFF424C8A)

    val TextPrimary = Color(0xFFF1F5F9)
    val TextSecondary = Color(0xFFA5B0D6)
    val TextMuted = Color(0xFF6B749E)

    // Neon accents matching Shyntax Studio reference
    val NeonCyan = Color(0xFF38BDF8)
    val NeonBlue = Color(0xFF3B82F6)
    val NeonIndigo = Color(0xFF6366F1)
    val NeonViolet = Color(0xFF8B5CF6)
    val NeonMagenta = Color(0xFFEC4899)

    val Teal = Color(0xFF2DD4BF)
    val TealDark = Color(0xFF0F766E)
    val PlayGreen = Color(0xFF3B82F6)
    val RecordRed = Color(0xFFFF2E4C)
    val SoloAmber = Color(0xFFF59E0B)
    val MuteBlue = Color(0xFF38BDF8)
    val MeterGreen = Color(0xFF2DD4BF)
    val MeterYellow = Color(0xFFFBBF24)
    val MeterRed = Color(0xFFFF3B5C)

    val PrimaryGradient = Brush.horizontalGradient(
        listOf(Color(0xFF6366F1), Color(0xFF8B5CF6), Color(0xFF3B82F6))
    )

    val SmartToolBorderGradient = Brush.horizontalGradient(
        listOf(Color(0xFF38BDF8), Color(0xFFA855F7), Color(0xFFEC4899), Color(0xFFF59E0B))
    )

    val PanelTopGlow = Brush.horizontalGradient(
        listOf(
            Color.Transparent,
            Color(0xFF6366F1).copy(alpha = 0.45f),
            Color(0xFF38BDF8).copy(alpha = 0.55f),
            Color(0xFF8B5CF6).copy(alpha = 0.45f),
            Color.Transparent
        )
    )
}

private val StudioColorScheme = darkColorScheme(
    primary = StudioColors.NeonViolet,
    onPrimary = Color(0xFFFFFFFF),
    secondary = StudioColors.NeonCyan,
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
