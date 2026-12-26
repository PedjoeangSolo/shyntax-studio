package studio.shyntax.soundcraft.ui.components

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
import androidx.compose.material.icons.filled.Piano
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Redo
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Undo
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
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
    isRustActive: Boolean,
    showRackDrawer: Boolean,
    showKeysDock: Boolean,
    onPlayPause: () -> Unit,
    onStop: () -> Unit,
    onRecord: () -> Unit,
    onToggleLoop: () -> Unit,
    onToggleMetronome: () -> Unit,
    onUndo: () -> Unit,
    onRedo: () -> Unit,
    onSelectTab: (WorkspaceTab) -> Unit,
    onToggleRack: () -> Unit,
    onToggleKeys: () -> Unit,
    onOpenSessions: () -> Unit,
    onOpenBounce: () -> Unit,
    onOpenTempo: () -> Unit
) {
    val safeBeat = playheadBeat.coerceAtLeast(0f)
    val beatsPerBar = session.timeSigNumerator.coerceAtLeast(1)
    val barNum = (safeBeat / beatsPerBar).toInt() + 1
    val beatInBar = (safeBeat % beatsPerBar).toInt() + 1
    val sixteenth = ((safeBeat % 1f) * 4f).toInt().coerceIn(0, 3) + 1

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(StudioColors.BgPanel)
    ) {
        // Signature FL Orange top hairline accent
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(2.dp)
                .background(StudioColors.PanelTopGlow)
        )

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(54.dp)
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(7.dp)
        ) {
            // Brand + Song Menu + Rust Native Engine Pill
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .background(StudioColors.BgSurface)
                    .border(1.dp, StudioColors.Border, RoundedCornerShape(8.dp))
                    .clickable(onClick = onOpenSessions)
                    .padding(horizontal = 8.dp, vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(7.dp)
            ) {
                Image(
                    painter = painterResource(id = R.drawable.ic_soundcraft_mark),
                    contentDescription = "Shyntax Studio",
                    modifier = Modifier.size(26.dp)
                )
                Column(modifier = Modifier.width(104.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = "SHYNTAX",
                            color = StudioColors.FlOrange,
                            fontSize = 8.sp,
                            fontWeight = FontWeight.ExtraBold,
                            letterSpacing = 0.8.sp,
                            maxLines = 1
                        )
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(3.dp))
                                .background(
                                    if (isRustActive) StudioColors.FlOrange.copy(alpha = 0.22f)
                                    else StudioColors.BgControl
                                )
                                .border(
                                    0.75.dp,
                                    if (isRustActive) StudioColors.FlOrange else StudioColors.Border,
                                    RoundedCornerShape(3.dp)
                                )
                                .padding(horizontal = 4.dp, vertical = 0.5.dp)
                        ) {
                            Text(
                                text = if (isRustActive) "RUST" else "JVM",
                                color = if (isRustActive) StudioColors.FlOrange else StudioColors.TextMuted,
                                fontSize = 7.sp,
                                fontFamily = FontFamily.Monospace,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                    Text(
                        text = session.name,
                        color = StudioColors.TextPrimary,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Icon(
                    imageVector = Icons.Default.FolderOpen,
                    contentDescription = "Songs & Projects",
                    tint = StudioColors.TextSecondary,
                    modifier = Modifier.size(15.dp)
                )
            }

            // FL Studio Mobile Flat-Bevel Transport Strip
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .background(StudioColors.BgCanvas)
                    .border(1.dp, StudioColors.Border, RoundedCornerShape(8.dp))
                    .padding(horizontal = 4.dp, vertical = 3.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                TransportBtn(
                    icon = Icons.Default.SkipPrevious,
                    contentDescription = "Return to zero",
                    tint = StudioColors.TextSecondary,
                    onClick = onStop
                )
                TransportBtn(
                    icon = Icons.Default.Stop,
                    contentDescription = "Stop",
                    tint = StudioColors.TextPrimary,
                    onClick = onStop
                )
                // Play / Pause button
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(if (isPlaying) StudioColors.PlayGreen else StudioColors.BgControl)
                        .border(
                            1.dp,
                            if (isPlaying) StudioColors.PlayGreen else StudioColors.BorderLight,
                            RoundedCornerShape(6.dp)
                        )
                        .clickable(onClick = onPlayPause),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                        contentDescription = "Play/Pause",
                        tint = if (isPlaying) Color(0xFF0A1A12) else StudioColors.TextPrimary,
                        modifier = Modifier.size(20.dp)
                    )
                }
                // Record button
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(
                            if (isRecording) StudioColors.RecordRed else StudioColors.BgControl
                        )
                        .border(
                            1.dp,
                            if (isRecording) StudioColors.RecordRed else StudioColors.BorderLight,
                            RoundedCornerShape(6.dp)
                        )
                        .clickable(onClick = onRecord),
                    contentAlignment = Alignment.Center
                ) {
                    Box(
                        modifier = Modifier
                            .size(11.dp)
                            .clip(CircleShape)
                            .background(if (isRecording) Color.White else StudioColors.RecordRed)
                    )
                }
                TransportBtn(
                    icon = Icons.Default.Loop,
                    contentDescription = "Loop",
                    tint = if (session.loopEnabled) StudioColors.FlOrange else StudioColors.TextMuted,
                    bgColor = if (session.loopEnabled) StudioColors.FlOrange.copy(alpha = 0.16f) else Color.Transparent,
                    onClick = onToggleLoop
                )
                TransportBtn(
                    icon = Icons.Default.Timer,
                    contentDescription = "Metronome",
                    tint = if (session.metronomeEnabled) StudioColors.FlOrange else StudioColors.TextMuted,
                    bgColor = if (session.metronomeEnabled) StudioColors.FlOrange.copy(alpha = 0.16f) else Color.Transparent,
                    onClick = onToggleMetronome
                )
            }

            // FL LCD Position + BPM Display
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .background(Color(0xFF12151A))
                    .border(1.dp, StudioColors.Border, RoundedCornerShape(8.dp))
                    .clickable(onClick = onOpenTempo)
                    .padding(horizontal = 9.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Column(horizontalAlignment = Alignment.Start) {
                    Text(
                        text = "%03d:%02d:%02d".format(barNum, beatInBar, sixteenth),
                        color = StudioColors.FlOrange,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = formatMinSecs(safeBeat, session.bpm),
                        color = StudioColors.TextMuted,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 8.5.sp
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
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "BPM ${session.timeSigNumerator}/${session.timeSigDenominator}",
                        color = StudioColors.TextMuted,
                        fontSize = 7.5.sp
                    )
                }
            }

            // FL Studio Mobile Workspace Tabs (Playlist / Step Seq / Piano Roll / Mixer / Samples)
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .background(StudioColors.BgCanvas)
                    .border(1.dp, StudioColors.Border, RoundedCornerShape(8.dp))
                    .padding(3.dp),
                horizontalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                WorkspaceTab.entries.forEach { tab ->
                    val selected = tab == activeTab
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(if (selected) StudioColors.FlOrange else Color.Transparent)
                            .clickable { onSelectTab(tab) }
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = tab.label,
                            color = if (selected) Color(0xFF1A0D02) else StudioColors.TextSecondary,
                            fontSize = 10.5.sp,
                            fontWeight = if (selected) FontWeight.ExtraBold else FontWeight.SemiBold,
                            maxLines = 1
                        )
                    }
                }
            }

            // Right Controls: Undo/Redo + RACK Drawer + KEYS Dock + Master VU + WAV Bounce
            Row(
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                TransportBtn(
                    icon = Icons.Default.Undo,
                    contentDescription = "Undo",
                    tint = if (canUndo) StudioColors.TextPrimary else StudioColors.TextMuted.copy(alpha = 0.35f),
                    onClick = { if (canUndo) onUndo() }
                )
                TransportBtn(
                    icon = Icons.Default.Redo,
                    contentDescription = "Redo",
                    tint = if (canRedo) StudioColors.TextPrimary else StudioColors.TextMuted.copy(alpha = 0.35f),
                    onClick = { if (canRedo) onRedo() }
                )

                // FL Channel Rack Drawer toggle
                TogglePillButton(
                    icon = Icons.Default.Tune,
                    label = "RACK",
                    active = showRackDrawer,
                    onClick = onToggleRack
                )

                // FL Bottom Keys/Pads Performance Dock toggle
                TogglePillButton(
                    icon = Icons.Default.Piano,
                    label = "KEYS",
                    active = showKeysDock,
                    onClick = onToggleKeys
                )

                // Mini Master VU
                Box(
                    modifier = Modifier
                        .width(6.dp)
                        .height(28.dp)
                        .clip(RoundedCornerShape(3.dp))
                        .background(StudioColors.BgCanvas)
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
                                    else -> StudioColors.MeterGreen
                                }
                            )
                    )
                }

                Spacer(Modifier.width(1.dp))

                // WAV Bounce Export
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(7.dp))
                        .background(StudioColors.BgControl)
                        .border(1.dp, StudioColors.FlOrange.copy(alpha = 0.7f), RoundedCornerShape(7.dp))
                        .clickable(onClick = onOpenBounce)
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.FileDownload,
                        contentDescription = "Export WAV",
                        tint = StudioColors.FlOrange,
                        modifier = Modifier.size(13.dp)
                    )
                    Text(
                        text = "WAV",
                        color = StudioColors.FlOrange,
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
                .background(StudioColors.Border)
        )
    }
}

@Composable
private fun TogglePillButton(
    icon: ImageVector,
    label: String,
    active: Boolean,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(7.dp))
            .background(if (active) StudioColors.FlOrange.copy(alpha = 0.22f) else StudioColors.BgControl)
            .border(
                1.dp,
                if (active) StudioColors.FlOrange else StudioColors.Border,
                RoundedCornerShape(7.dp)
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 7.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = if (active) StudioColors.FlOrange else StudioColors.TextSecondary,
            modifier = Modifier.size(13.dp)
        )
        Text(
            text = label,
            color = if (active) StudioColors.FlOrange else StudioColors.TextSecondary,
            fontSize = 9.5.sp,
            fontWeight = FontWeight.Bold
        )
    }
}

@Composable
private fun TransportBtn(
    icon: ImageVector,
    contentDescription: String,
    tint: Color,
    bgColor: Color = Color.Transparent,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .size(30.dp)
            .clip(RoundedCornerShape(6.dp))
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
