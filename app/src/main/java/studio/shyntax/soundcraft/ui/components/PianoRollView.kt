package studio.shyntax.soundcraft.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import studio.shyntax.soundcraft.model.Clip
import studio.shyntax.soundcraft.model.Session
import studio.shyntax.soundcraft.model.SynthPreset
import studio.shyntax.soundcraft.model.Track
import studio.shyntax.soundcraft.model.TrackType
import studio.shyntax.soundcraft.model.isBlackKey
import studio.shyntax.soundcraft.model.midiNoteName
import studio.shyntax.soundcraft.ui.theme.StudioColors
import kotlin.math.abs

@Composable
fun PianoRollView(
    session: Session,
    selectedTrack: Track?,
    selectedClip: Clip?,
    playheadBeat: Float,
    onSelectTrack: (String) -> Unit,
    onSelectClip: (String, String) -> Unit,
    onChangePreset: (String, SynthPreset) -> Unit,
    onToggleNote: (String, String, Int, Float, Float) -> Unit,
    onPreviewNoteOn: (String, Int, SynthPreset) -> Unit,
    onPreviewNoteOff: (String, Int) -> Unit
) {
    val instrumentTracks = session.tracks.filter { it.type == TrackType.INSTRUMENT }
    val track = if (selectedTrack?.type == TrackType.INSTRUMENT) selectedTrack else instrumentTracks.firstOrNull()
    val clip = if (selectedClip != null && track?.clips?.any { it.id == selectedClip.id } == true) {
        selectedClip
    } else {
        track?.clips?.firstOrNull()
    }

    if (track == null || clip == null) {
        Box(
            modifier = Modifier.fillMaxSize().background(StudioColors.BgCanvas),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = "Tambahkan track Instrument dengan clip MIDI untuk membuka Piano Roll.",
                color = StudioColors.TextSecondary,
                fontSize = 13.sp
            )
        }
        return
    }

    var baseOctave by remember { mutableIntStateOf(3) }
    var noteDuration by remember { mutableFloatStateOf(0.5f) }
    val highMidi = (baseOctave + 3) * 12
    val lowMidi = (baseOctave + 1) * 12
    val pitches = (highMidi downTo lowMidi).toList()

    val rowHeight = 26.dp
    val stepWidth = 34.dp
    val stepsCount = (clip.lengthBeats * 4f).toInt().coerceAtLeast(16)
    val vScroll = rememberScrollState()
    val hScroll = rememberScrollState()
    val accent = Color(track.colorHex)

    val latestTrackId by rememberUpdatedState(track.id)
    val latestPreset by rememberUpdatedState(track.synthPreset)
    val latestNoteOn by rememberUpdatedState(onPreviewNoteOn)
    val latestNoteOff by rememberUpdatedState(onPreviewNoteOff)

    Column(modifier = Modifier.fillMaxSize().background(StudioColors.BgCanvas)) {
        // Top strip: Track selector, Clip selector, Synth Preset, Note Length, Octave
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(42.dp)
                .background(StudioColors.BgSurface)
                .border(1.dp, StudioColors.Border)
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            instrumentTracks.forEach { t ->
                val sel = t.id == track.id
                ChipToggle(t.name, sel, Color(t.colorHex)) { onSelectTrack(t.id) }
            }
            if (track.clips.size > 1) {
                Box(Modifier.width(1.dp).height(20.dp).background(StudioColors.Border))
                track.clips.forEach { c ->
                    ChipToggle(c.name, c.id == clip.id, StudioColors.NeonCyan) {
                        onSelectClip(track.id, c.id)
                    }
                }
            }
            Box(Modifier.width(1.dp).height(20.dp).background(StudioColors.Border))
            Text("SYNTH:", color = StudioColors.TextMuted, fontSize = 9.sp, fontWeight = FontWeight.Bold)
            SynthPreset.entries.forEach { p ->
                ChipToggle(p.label, track.synthPreset == p, StudioColors.NeonCyan) { onChangePreset(track.id, p) }
            }
            Box(Modifier.width(1.dp).height(20.dp).background(StudioColors.Border))
            Text("LEN:", color = StudioColors.TextMuted, fontSize = 9.sp, fontWeight = FontWeight.Bold)
            listOf(0.25f to "1/16", 0.5f to "1/8", 1f to "1/4", 2f to "1/2").forEach { (len, label) ->
                ChipToggle(label, abs(noteDuration - len) < 0.01f, StudioColors.SoloAmber) { noteDuration = len }
            }
            Box(Modifier.width(1.dp).height(20.dp).background(StudioColors.Border))
            ChipToggle("Oct-", false, StudioColors.TextSecondary) { baseOctave = (baseOctave - 1).coerceAtLeast(1) }
            Text("C$baseOctave–C${baseOctave + 2}", color = StudioColors.TextPrimary, fontFamily = FontFamily.Monospace, fontSize = 10.sp)
            ChipToggle("Oct+", false, StudioColors.TextSecondary) { baseOctave = (baseOctave + 1).coerceAtMost(5) }
        }

        // Grid + Keyboard
        Row(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(vScroll)
        ) {
            // Left playable piano keys
            Column(modifier = Modifier.width(68.dp)) {
                pitches.forEach { pitch ->
                    val black = isBlackKey(pitch)
                    val isC = pitch % 12 == 0
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(rowHeight)
                            .background(if (black) StudioColors.BgPanel else Color(0xFFECEFF4))
                            .border(0.5.dp, StudioColors.BgCanvas)
                            .pointerInput(pitch) {
                                detectTapGestures(
                                    onPress = {
                                        val tid = latestTrackId
                                        latestNoteOn(tid, pitch, latestPreset)
                                        try {
                                            tryAwaitRelease()
                                        } finally {
                                            latestNoteOff(tid, pitch)
                                        }
                                    }
                                )
                            }
                            .padding(horizontal = 6.dp),
                        contentAlignment = Alignment.CenterEnd
                    ) {
                        Text(
                            text = midiNoteName(pitch),
                            color = if (black) StudioColors.TextSecondary else Color(0xFF101124),
                            fontSize = 9.sp,
                            fontFamily = FontFamily.Monospace,
                            fontWeight = if (isC) FontWeight.Bold else FontWeight.Medium
                        )
                    }
                }
            }

            // Right note grid
            Box(
                modifier = Modifier
                    .weight(1f)
                    .horizontalScroll(hScroll)
            ) {
                Box(modifier = Modifier.width(stepWidth * stepsCount)) {
                    Column {
                        pitches.forEach { pitch ->
                            val black = isBlackKey(pitch)
                            Row(
                                modifier = Modifier
                                    .height(rowHeight)
                                    .background(if (black) StudioColors.BgCanvas else StudioColors.BgPanel)
                            ) {
                                for (s in 0 until stepsCount) {
                                    val isBar = s % 16 == 0
                                    val isBeat = s % 4 == 0
                                    val beatPos = s / 4f
                                    Box(
                                        modifier = Modifier
                                            .width(stepWidth)
                                            .fillMaxHeight()
                                            .border(
                                                width = if (isBar) 1.dp else 0.5.dp,
                                                color = when {
                                                    isBar -> StudioColors.BorderLight
                                                    isBeat -> StudioColors.Border
                                                    else -> StudioColors.Border.copy(alpha = 0.35f)
                                                }
                                            )
                                            .clickable {
                                                // toggleMidiNote plays a finite 240ms preview when adding a note (no stuck notes!)
                                                onToggleNote(track.id, clip.id, pitch, beatPos, noteDuration)
                                            }
                                    )
                                }
                            }
                        }
                    }

                    // Render active notes
                    clip.notes.forEach { note ->
                        val rowIdx = pitches.indexOf(note.pitch)
                        if (rowIdx >= 0) {
                            Box(
                                modifier = Modifier
                                    .offset(
                                        x = stepWidth * (note.startBeat * 4f),
                                        y = rowHeight * rowIdx + 2.dp
                                    )
                                    .width((stepWidth * (note.durationBeats * 4f)).coerceAtLeast(18.dp) - 2.dp)
                                    .height(rowHeight - 4.dp)
                                    .clip(RoundedCornerShape(4.dp))
                                    .background(accent.copy(alpha = 0.92f))
                                    .border(1.dp, Color.White.copy(alpha = 0.75f), RoundedCornerShape(4.dp))
                                    .clickable {
                                        onToggleNote(track.id, clip.id, note.pitch, note.startBeat, note.durationBeats)
                                    }
                                    .padding(horizontal = 4.dp),
                                contentAlignment = Alignment.CenterStart
                            ) {
                                Text(
                                    text = midiNoteName(note.pitch),
                                    color = Color(0xFF070A16),
                                    fontSize = 8.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }

                    // Playhead line
                    val relPlayhead = playheadBeat - clip.startBeat
                    if (relPlayhead in 0f..clip.lengthBeats) {
                        Box(
                            modifier = Modifier
                                .offset(x = stepWidth * (relPlayhead * 4f))
                                .width(2.5.dp)
                                .height(rowHeight * pitches.size)
                                .background(StudioColors.NeonCyan)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ChipToggle(label: String, selected: Boolean, accent: Color, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(5.dp))
            .background(if (selected) accent.copy(alpha = 0.24f) else StudioColors.BgControl)
            .border(1.dp, if (selected) accent else StudioColors.Border, RoundedCornerShape(5.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 4.dp)
    ) {
        Text(
            text = label,
            color = if (selected) accent else StudioColors.TextSecondary,
            fontSize = 10.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1
        )
    }
}
