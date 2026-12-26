package studio.shyntax.soundcraft.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.FileDownload
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Loop
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Redo
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.Undo
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import studio.shyntax.soundcraft.R
import studio.shyntax.soundcraft.model.Session
import studio.shyntax.soundcraft.model.WorkspaceTab
import studio.shyntax.soundcraft.model.formatMinSecs
import studio.shyntax.soundcraft.ui.theme.StudioColors

@Composable
fun TransportBar(
    session: Session,
    playheadBeat: Float,
    isPlaying: Boolean,
    isRecording: Boolean,
    activeTab: WorkspaceTab,
    canUndo: Boolean,
    canRedo: Boolean,
    masterLevel: Float,
    onPlayPause: () -> Unit,
    onStop: () -> Unit,
    onRecord: () -> Unit,
    onToggleLoop: () -> Unit,
    onToggleMetronome: () -> Unit,
    onUndo: () -> Unit,
    onRedo: () -> Unit,
    onSelectTab: (WorkspaceTab) -> Unit,
    onOpenSessions: () -> Unit,
    onOpenBounce: () -> Unit,
    onOpenTempo: () -> Unit
) {
    val safeBeat = playheadBeat.coerceAtLeast(0f)
    val beatsPerBar = session.timeSigNumerator.coerceAtLeast(1)
    val barNum = (safeBeat / beatsPerBar).toInt() + 1
    val beatInBar = (safeBeat % beatsPerBar).toInt() + 1

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(
                Brush.verticalGradient(
                    listOf(Color(0xFF13162D), Color(0xFF0D0F21))
                )
            )
    ) {
        // Subtle luminous neon accent line along the very top edge
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(1.5.dp)
                .background(StudioColors.PanelTopGlow)
        )

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(60.dp)
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            // Brand + Session card
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(10.dp))
                    .background(
                        Brush.horizontalGradient(
                            listOf(Color(0xFF171B38), Color(0xFF11142A))
                        )
                    )
                    .border(
                        1.dp,
                        Brush.horizontalGradient(
                            listOf(StudioColors.NeonViolet.copy(alpha = 0.55f), StudioColors.Border)
                        ),
                        RoundedCornerShape(10.dp)
                    )
                    .clickable(onClick = onOpenSessions)
                    .padding(horizontal = 9.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Image(
                    painter = painterResource(id = R.drawable.ic_soundcraft_mark),
                    contentDescription = "Shyntax Studio",
                    modifier = Modifier.size(30.dp)
                )
                Column(modifier = Modifier.width(106.dp)) {
                    Text(
                        text = buildAnnotatedString {
                            withStyle(SpanStyle(color = StudioColors.TextPrimary, fontWeight = FontWeight.Bold)) {
                                append("SHYNTAX ")
                            }
                            withStyle(SpanStyle(color = StudioColors.NeonCyan, fontWeight = FontWeight.Bold)) {
                                append("STUDIO")
                            }
                        },
                        fontSize = 8.sp,
                        letterSpacing = 1.sp,
                        maxLines = 1
                    )
                    Text(
                        text = session.name,
                        color = Color.White,
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Icon(
                    imageVector = Icons.Default.FolderOpen,
                    contentDescription = "Sessions",
                    tint = StudioColors.TextSecondary,
                    modifier = Modifier.size(16.dp)
                )
            }

            // Transport Controls Glass Capsule with glowing Play & Record orbs
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(12.dp))
                    .background(Color(0xFF12152B))
                    .border(1.dp, StudioColors.Border, RoundedCornerShape(12.dp))
                    .padding(horizontal = 6.dp, vertical = 3.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                TransportIconButton(
                    icon = Icons.Default.SkipPrevious,
                    contentDescription = "Return to zero",
                    tint = StudioColors.TextSecondary,
                    onClick = onStop
                )
                TransportIconButton(
                    icon = Icons.Default.Stop,
                    contentDescription = "Stop",
                    tint = StudioColors.TextPrimary,
                    onClick = onStop
                )

                // Glowing Neon Blue/Violet Play Orb
                GlowingOrbButton(
                    outerColor = StudioColors.NeonBlue,
                    innerStart = Color(0xFF6366F1),
                    innerEnd = Color(0xFF2563EB),
                    active = isPlaying,
                    onClick = onPlayPause
                ) {
                    Icon(
                        imageVector = if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                        contentDescription = "Play/Pause",
                        tint = Color.White,
                        modifier = Modifier.size(20.dp)
                    )
                }

                // Glowing Neon Red Record Orb
                GlowingOrbButton(
                    outerColor = StudioColors.RecordRed,
                    innerStart = Color(0xFFFF3B5C),
                    innerEnd = Color(0xFFC8102E),
                    active = isRecording,
                    onClick = onRecord
                ) {
                    Box(
                        modifier = Modifier
                            .size(10.dp)
                            .clip(CircleShape)
                            .background(Color.White)
                    )
                }

                TransportIconButton(
                    icon = Icons.Default.Loop,
                    contentDescription = "Loop",
                    tint = if (session.loopEnabled) StudioColors.NeonCyan else StudioColors.TextMuted,
                    bgColor = if (session.loopEnabled) StudioColors.NeonCyan.copy(alpha = 0.14f) else Color.Transparent,
                    onClick = onToggleLoop
                )
                TransportIconButton(
                    icon = Icons.Default.Timer,
                    contentDescription = "Metronome",
                    tint = if (session.metronomeEnabled) StudioColors.SoloAmber else StudioColors.TextMuted,
                    bgColor = if (session.metronomeEnabled) StudioColors.SoloAmber.copy(alpha = 0.16f) else Color.Transparent,
                    onClick = onToggleMetronome
                )
            }

            // Counter LCD + BPM Capsule
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(10.dp))
                    .background(
                        Brush.verticalGradient(
                            listOf(Color(0xFF0E1228), Color(0xFF090B19))
                        )
                    )
                    .border(
                        1.dp,
                        Brush.horizontalGradient(
                            listOf(
                                StudioColors.NeonCyan.copy(alpha = 0.65f),
                                StudioColors.NeonIndigo.copy(alpha = 0.55f)
                            )
                        ),
                        RoundedCornerShape(10.dp)
                    )
                    .clickable(onClick = onOpenTempo)
                    .padding(horizontal = 11.dp, vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Column(horizontalAlignment = Alignment.Start) {
                    Text(
                        text = "%02d | %d".format(barNum, beatInBar),
                        color = StudioColors.NeonCyan,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = formatMinSecs(safeBeat, session.bpm),
                        color = StudioColors.TextMuted,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 9.sp
                    )
                }
                Box(
                    modifier = Modifier
                        .width(1.dp)
                        .height(26.dp)
                        .background(StudioColors.BorderLight.copy(alpha = 0.6f))
                )
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = "${session.bpm.toInt()}",
                        color = Color.White,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "BPM ${session.timeSigNumerator}/${session.timeSigDenominator}",
                        color = StudioColors.TextMuted,
                        fontSize = 8.sp
                    )
                }
            }

            // Workspace Tabs Pill (Edit / Mix / Piano / Drums / Library / FX)
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(10.dp))
                    .background(Color(0xFF101327))
                    .border(1.dp, StudioColors.Border, RoundedCornerShape(10.dp))
                    .padding(3.dp),
                horizontalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                WorkspaceTab.entries.forEach { tab ->
                    val selected = tab == activeTab
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(7.dp))
                            .then(
                                if (selected) {
                                    Modifier
                                        .background(StudioColors.PrimaryGradient)
                                        .border(
                                            1.dp,
                                            StudioColors.NeonCyan.copy(alpha = 0.55f),
                                            RoundedCornerShape(7.dp)
                                        )
                                } else {
                                    Modifier.background(Color.Transparent)
                                }
                            )
                            .clickable { onSelectTab(tab) }
                            .padding(horizontal = 11.dp, vertical = 7.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = tab.label,
                            color = if (selected) Color.White else StudioColors.TextSecondary,
                            fontSize = 11.sp,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                            maxLines = 1
                        )
                    }
                }
            }

            // Undo / Redo + Master mini meter + WAV Bounce
            Row(
                horizontalArrangement = Arrangement.spacedBy(3.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                TransportIconButton(
                    icon = Icons.Default.Undo,
                    contentDescription = "Undo",
                    tint = if (canUndo) StudioColors.TextPrimary else StudioColors.TextMuted.copy(alpha = 0.35f),
                    onClick = { if (canUndo) onUndo() }
                )
                TransportIconButton(
                    icon = Icons.Default.Redo,
                    contentDescription = "Redo",
                    tint = if (canRedo) StudioColors.TextPrimary else StudioColors.TextMuted.copy(alpha = 0.35f),
                    onClick = { if (canRedo) onRedo() }
                )

                // Mini Master Meter
                Box(
                    modifier = Modifier
                        .width(6.dp)
                        .height(28.dp)
                        .clip(RoundedCornerShape(3.dp))
                        .background(Color(0xFF090B17))
                        .border(0.5.dp, StudioColors.Border, RoundedCornerShape(3.dp))
                ) {
                    val fill = masterLevel.coerceIn(0f, 1f)
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height((28f * fill).dp)
                            .align(Alignment.BottomCenter)
                            .background(
                                when {
                                    fill > 0.92f -> StudioColors.MeterRed
                                    fill > 0.72f -> StudioColors.MeterYellow
                                    else -> StudioColors.NeonCyan
                                }
                            )
                    )
                }

                Spacer(Modifier.width(2.dp))

                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(Color(0xFF181D3B))
                        .border(
                            1.dp,
                            Brush.horizontalGradient(
                                listOf(StudioColors.NeonCyan.copy(alpha = 0.7f), StudioColors.NeonViolet.copy(alpha = 0.7f))
                            ),
                            RoundedCornerShape(8.dp)
                        )
                        .clickable(onClick = onOpenBounce)
                        .padding(horizontal = 9.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.FileDownload,
                        contentDescription = "Bounce WAV",
                        tint = StudioColors.NeonCyan,
                        modifier = Modifier.size(14.dp)
                    )
                    Text(
                        text = "WAV",
                        color = StudioColors.NeonCyan,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(1.dp)
                .background(StudioColors.Border.copy(alpha = 0.75f))
        )
    }
}

@Composable
private fun GlowingOrbButton(
    outerColor: Color,
    innerStart: Color,
    innerEnd: Color,
    active: Boolean,
    onClick: () -> Unit,
    content: @Composable () -> Unit
) {
    Box(
        modifier = Modifier
            .size(42.dp)
            .clip(CircleShape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        // Multi-ring radial glow halo drawn cleanly on Canvas
        Canvas(modifier = Modifier.fillMaxSize()) {
            val haloAlpha = if (active) 0.55f else 0.30f
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(outerColor.copy(alpha = haloAlpha), Color.Transparent),
                    radius = size.minDimension * 0.5f
                ),
                radius = size.minDimension * 0.5f
            )
            drawCircle(
                color = outerColor.copy(alpha = if (active) 0.9f else 0.5f),
                radius = size.minDimension * 0.39f,
                style = androidx.compose.ui.graphics.drawscope.Stroke(width = 1.6f * density)
            )
        }
        Box(
            modifier = Modifier
                .size(28.dp)
                .clip(CircleShape)
                .background(Brush.linearGradient(listOf(innerStart, innerEnd)))
                .border(1.dp, Color.White.copy(alpha = if (active) 0.75f else 0.35f), CircleShape),
            contentAlignment = Alignment.Center
        ) {
            content()
        }
    }
}

@Composable
private fun TransportIconButton(
    icon: ImageVector,
    contentDescription: String,
    tint: Color,
    bgColor: Color = Color.Transparent,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .size(32.dp)
            .clip(RoundedCornerShape(7.dp))
            .background(bgColor)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = tint,
            modifier = Modifier.size(17.dp)
        )
    }
}
