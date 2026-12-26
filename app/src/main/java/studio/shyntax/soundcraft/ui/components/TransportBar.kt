package studio.shyntax.soundcraft.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.FiberManualRecord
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import studio.shyntax.soundcraft.model.Session
import studio.shyntax.soundcraft.model.WorkspaceTab
import studio.shyntax.soundcraft.model.formatBarsBeats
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
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(StudioColors.BgPanel)
            .border(width = 1.dp, color = StudioColors.Border)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(54.dp)
                .padding(horizontal = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            // Brand + Session button
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .background(StudioColors.BgSurface)
                    .border(1.dp, StudioColors.Border, RoundedCornerShape(8.dp))
                    .clickable(onClick = onOpenSessions)
                    .padding(horizontal = 9.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                androidx.compose.foundation.Image(
                    painter = androidx.compose.ui.res.painterResource(id = studio.shyntax.soundcraft.R.drawable.ic_soundcraft_mark),
                    contentDescription = "SoundCraft",
                    modifier = Modifier.size(22.dp)
                )
                Column(modifier = Modifier.width(96.dp)) {
                    Text(
                        text = "SOUNDCRAFT",
                        color = StudioColors.Teal,
                        fontSize = 8.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 1.2.sp,
                        maxLines = 1
                    )
                    Text(
                        text = session.name,
                        color = StudioColors.TextPrimary,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Icon(
                    imageVector = Icons.Default.FolderOpen,
                    contentDescription = "Sessions",
                    tint = StudioColors.TextSecondary,
                    modifier = Modifier.size(15.dp)
                )
            }

            // Transport Controls
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .background(StudioColors.BgCanvas)
                    .border(1.dp, StudioColors.Border, RoundedCornerShape(8.dp))
                    .padding(horizontal = 4.dp, vertical = 3.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(2.dp)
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
                TransportIconButton(
                    icon = if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                    contentDescription = "Play/Pause",
                    tint = if (isPlaying) Color(0xFF042613) else StudioColors.PlayGreen,
                    bgColor = if (isPlaying) StudioColors.PlayGreen else Color.Transparent,
                    onClick = onPlayPause
                )
                TransportIconButton(
                    icon = Icons.Default.FiberManualRecord,
                    contentDescription = "Record",
                    tint = if (isRecording) Color.White else StudioColors.RecordRed,
                    bgColor = if (isRecording) StudioColors.RecordRed else Color.Transparent,
                    onClick = onRecord
                )
                Spacer(Modifier.width(2.dp))
                TransportIconButton(
                    icon = Icons.Default.Loop,
                    contentDescription = "Loop",
                    tint = if (session.loopEnabled) StudioColors.Teal else StudioColors.TextMuted,
                    bgColor = if (session.loopEnabled) StudioColors.Teal.copy(alpha = 0.18f) else Color.Transparent,
                    onClick = onToggleLoop
                )
                TransportIconButton(
                    icon = Icons.Default.Timer,
                    contentDescription = "Metronome",
                    tint = if (session.metronomeEnabled) StudioColors.SoloAmber else StudioColors.TextMuted,
                    bgColor = if (session.metronomeEnabled) StudioColors.SoloAmber.copy(alpha = 0.18f) else Color.Transparent,
                    onClick = onToggleMetronome
                )
            }

            // Counter LCD + BPM
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .background(Color(0xFF0C0E12))
                    .border(1.dp, StudioColors.BorderLight, RoundedCornerShape(8.dp))
                    .clickable(onClick = onOpenTempo)
                    .padding(horizontal = 10.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Column(horizontalAlignment = Alignment.Start) {
                    Text(
                        text = formatBarsBeats(playheadBeat, session.timeSigNumerator),
                        color = StudioColors.Teal,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = formatMinSecs(playheadBeat, session.bpm),
                        color = StudioColors.TextMuted,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 9.sp
                    )
                }
                Box(
                    modifier = Modifier
                        .width(1.dp)
                        .height(24.dp)
                        .background(StudioColors.Border)
                )
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = "${session.bpm.toInt()}",
                        color = StudioColors.TextPrimary,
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

            Spacer(Modifier.weight(1f))

            // Workspace Tabs
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .background(StudioColors.BgCanvas)
                    .border(1.dp, StudioColors.Border, RoundedCornerShape(8.dp))
                    .padding(2.dp),
                horizontalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                WorkspaceTab.entries.forEach { tab ->
                    val selected = tab == activeTab
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(if (selected) StudioColors.Teal else Color.Transparent)
                            .clickable { onSelectTab(tab) }
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = tab.label,
                            color = if (selected) Color(0xFF062621) else StudioColors.TextSecondary,
                            fontSize = 11.sp,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                            maxLines = 1
                        )
                    }
                }
            }

            // Undo / Redo + Bounce
            Row(horizontalArrangement = Arrangement.spacedBy(2.dp), verticalAlignment = Alignment.CenterVertically) {
                TransportIconButton(
                    icon = Icons.Default.Undo,
                    contentDescription = "Undo",
                    tint = if (canUndo) StudioColors.TextPrimary else StudioColors.TextMuted.copy(alpha = 0.4f),
                    onClick = { if (canUndo) onUndo() }
                )
                TransportIconButton(
                    icon = Icons.Default.Redo,
                    contentDescription = "Redo",
                    tint = if (canRedo) StudioColors.TextPrimary else StudioColors.TextMuted.copy(alpha = 0.4f),
                    onClick = { if (canRedo) onRedo() }
                )
                // Mini master meter bar
                Box(
                    modifier = Modifier
                        .width(6.dp)
                        .height(26.dp)
                        .clip(RoundedCornerShape(3.dp))
                        .background(StudioColors.BgCanvas)
                ) {
                    val fill = masterLevel.coerceIn(0f, 1f)
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height((26f * fill).dp)
                            .align(Alignment.BottomCenter)
                            .background(
                                when {
                                    fill > 0.92f -> StudioColors.MeterRed
                                    fill > 0.72f -> StudioColors.MeterYellow
                                    else -> StudioColors.MeterGreen
                                }
                            )
                    )
                }
                Spacer(Modifier.width(2.dp))
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(7.dp))
                        .background(StudioColors.BgElevated)
                        .border(1.dp, StudioColors.TealDark, RoundedCornerShape(7.dp))
                        .clickable(onClick = onOpenBounce)
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.FileDownload,
                        contentDescription = "Bounce WAV",
                        tint = StudioColors.Teal,
                        modifier = Modifier.size(14.dp)
                    )
                    Text(
                        text = "WAV",
                        color = StudioColors.Teal,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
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
            .size(34.dp)
            .clip(RoundedCornerShape(6.dp))
            .background(bgColor)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = tint,
            modifier = Modifier.size(18.dp)
        )
    }
}
