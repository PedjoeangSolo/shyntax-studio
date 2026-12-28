package studio.shyntax.soundcraft.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import studio.shyntax.soundcraft.model.Session
import studio.shyntax.soundcraft.ui.theme.StudioColors as Ink

@Composable
fun TransportBar(
    session: Session,
    playheadBeat: Float,
    isPlaying: Boolean,
    isRecording: Boolean,
    canUndo: Boolean,
    canRedo: Boolean,
    masterLevel: Float,
    isRustActive: Boolean,
    output: String,
    underruns: Int,
    showRackDrawer: Boolean,
    showKeysDock: Boolean,
    onPlayPause: () -> Unit,
    onStop: () -> Unit,
    onRecord: () -> Unit,
    onToggleLoop: () -> Unit,
    onToggleMetronome: () -> Unit,
    onUndo: () -> Unit,
    onRedo: () -> Unit,
    onToggleRack: () -> Unit,
    onToggleKeys: () -> Unit,
    onOpenSessions: () -> Unit,
    onOpenBounce: () -> Unit,
    onOpenTempo: () -> Unit
) {
    var expanded by remember { mutableStateOf(false) }
    val beat = playheadBeat.coerceAtLeast(0f)
    val beats = session.timeSigNumerator.coerceAtLeast(1)
    val position = "${(beat / beats).toInt() + 1} · ${beat.toInt() % beats + 1}"
    BoxWithConstraints(Modifier.fillMaxWidth().background(Ink.BgPanel)) {
        val wide = maxWidth >= 810.dp
        val regular = maxWidth >= 568.dp
        val showLoop = maxWidth >= 470.dp
        val showProject = maxWidth >= 380.dp
        Row(Modifier.fillMaxWidth().height(52.dp).padding(horizontal = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceEvenly) {
            if (showProject) {
                Column(Modifier.weight(1f).clip(RoundedCornerShape(12.dp))
                    .clickable(onClick = onOpenSessions).padding(horizontal = 8.dp, vertical = 2.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("SHYNTAX", color = Ink.Accent, fontSize = 10.sp, lineHeight = 14.sp, fontWeight = FontWeight.Bold)
                        if (regular) {
                            Text(if (isRustActive) "RUST" else "JVM", Modifier.padding(start = 6.dp),
                                color = Ink.NeonViolet, fontSize = 9.sp, lineHeight = 14.sp)
                        }
                    }
                    Text(session.name, color = Ink.TextPrimary, fontSize = 13.sp, lineHeight = 18.sp, maxLines = 1,
                        overflow = TextOverflow.Ellipsis)
                }
            }
            if (wide) {
                Control(Icons.Rounded.Undo, "Undo", onUndo, enabled = canUndo)
                Control(Icons.Rounded.Redo, "Redo", onRedo, enabled = canRedo)
            }
            Control(Icons.Rounded.SkipPrevious, "Stop", onStop)
            Control(if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                if (isPlaying) "Pause" else "Play", onPlayPause, highlighted = true)
            Control(Icons.Rounded.FiberManualRecord, "Record", onRecord, isRecording, Ink.RecordRed)
            if (showLoop) Control(Icons.Rounded.Loop, "Loop", onToggleLoop, session.loopEnabled)
            if (wide) Control(Icons.Rounded.Timer, "Metronome", onToggleMetronome, session.metronomeEnabled)
            Column(Modifier.width(76.dp).height(48.dp).clip(RoundedCornerShape(12.dp))
                .background(Ink.BgCanvas).clickable(onClick = onOpenTempo),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center) {
                Text(position, color = Ink.Accent, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                Text("${session.bpm.toInt()} BPM", color = Ink.TextSecondary, fontSize = 11.sp)
            }
            if (regular) {
                Control(Icons.Rounded.Tune, "RACK", onToggleRack, showRackDrawer)
                Control(Icons.Rounded.Piano, "KEYS", onToggleKeys, showKeysDock)
            }
            if (wide) Control(Icons.Rounded.FileDownload, "Export WAV", onOpenBounce)
            Box(Modifier.padding(horizontal = 6.dp).width(5.dp).height(34.dp)
                .clip(CircleShape).background(Ink.BgControl)) {
                Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth()
                    .fillMaxHeight(masterLevel.coerceIn(0f, 1f))
                    .background(if (masterLevel >= 1f) Ink.RecordRed else Ink.Accent))
            }
            Box {
                Control(Icons.Rounded.MoreVert, "More", { expanded = true })
                DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false },
                    containerColor = Ink.BgSurface) {
                    Text("$output  •  Gangguan audio $underruns", Modifier.padding(16.dp),
                        color = Ink.TextSecondary, fontSize = 12.sp)
                    @Composable fun item(label: String, action: () -> Unit, enabled: Boolean = true) {
                        DropdownMenuItem(text = { Text(label) }, enabled = enabled,
                            onClick = { expanded = false; action() })
                    }
                    item("Projects", onOpenSessions)
                    item("Export WAV", onOpenBounce)
                    if (!wide) {
                        item("Undo", onUndo, canUndo)
                        item("Redo", onRedo, canRedo)
                        item(if (session.metronomeEnabled) "Metronome off" else "Metronome on", onToggleMetronome)
                    }
                    if (!showLoop) item("Loop", onToggleLoop)
                    if (!regular) {
                        item("RACK", onToggleRack)
                        item("KEYS", onToggleKeys)
                    }
                }
            }
        }
    }
}

@Composable
private fun Control(
    icon: ImageVector, label: String, action: () -> Unit,
    highlighted: Boolean = false, accent: Color = Ink.Accent, enabled: Boolean = true
) {
    Box(Modifier.size(48.dp).clip(CircleShape).clickable(enabled = enabled, onClick = action)
        .padding(3.dp).clip(CircleShape).background(if (highlighted) accent else Color.Transparent),
        contentAlignment = Alignment.Center) {
        val tint = when {
            !enabled -> Ink.BorderLight
            highlighted -> Ink.BgCanvas
            accent == Ink.RecordRed -> accent
            else -> Ink.TextPrimary
        }
        Icon(icon, label, Modifier.size(24.dp), tint)
    }
}
