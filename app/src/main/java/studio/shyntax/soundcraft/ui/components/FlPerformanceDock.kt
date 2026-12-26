package studio.shyntax.soundcraft.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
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
import studio.shyntax.soundcraft.model.DrumPadInfo
import studio.shyntax.soundcraft.model.SynthPreset
import studio.shyntax.soundcraft.model.Track
import studio.shyntax.soundcraft.model.TrackType
import studio.shyntax.soundcraft.model.midiNoteName
import studio.shyntax.soundcraft.ui.theme.StudioColors

/**
 * FL Studio Mobile-style collapsible bottom Performance Dock:
 * - Shows a 2-octave playable touchscreen piano keyboard for Instrument tracks
 * - Automatically switches to 8 responsive MPC Drum Pads for Drum tracks
 */
@Composable
fun FlPerformanceDock(
    track: Track?,
    onNoteOn: (String, Int, SynthPreset) -> Unit,
    onNoteOff: (String, Int) -> Unit,
    onTriggerDrum: (String, DrumPadInfo) -> Unit
) {
    if (track == null) return
    var baseOctave by remember { mutableIntStateOf(4) } // C4..B5
    val latestTrackId by rememberUpdatedState(track.id)
    val latestPreset by rememberUpdatedState(track.synthPreset)
    val latestOnNoteOn by rememberUpdatedState(onNoteOn)
    val latestOnNoteOff by rememberUpdatedState(onNoteOff)
    val latestOnDrum by rememberUpdatedState(onTriggerDrum)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .height(136.dp)
            .background(StudioColors.BgPanel)
            .border(1.dp, StudioColors.Border)
    ) {
        // Mini dock control strip
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(26.dp)
                .background(StudioColors.BgSurface)
                .padding(horizontal = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = if (track.type == TrackType.DRUM) "DRUM PADS · ${track.name}" else "KEYS · ${track.name} (${track.synthPreset.label})",
                color = StudioColors.FlOrange,
                fontSize = 9.5.sp,
                fontWeight = FontWeight.Bold
            )
            Spacer(Modifier.weight(1f))
            if (track.type != TrackType.DRUM) {
                DockSmallBtn("Oct -") { baseOctave = (baseOctave - 1).coerceAtLeast(1) }
                Text("C$baseOctave–B${baseOctave + 1}", color = StudioColors.TextPrimary, fontFamily = FontFamily.Monospace, fontSize = 9.5.sp)
                DockSmallBtn("Oct +") { baseOctave = (baseOctave + 1).coerceAtMost(6) }
            }
        }

        if (track.type == TrackType.DRUM) {
            // 1x8 wide MPC live drum pad strip
            Row(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(6.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                DrumPadInfo.entries.forEach { pad ->
                    val c = Color(pad.colorHex)
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .clip(RoundedCornerShape(8.dp))
                            .background(c.copy(alpha = 0.22f))
                            .border(1.5.dp, c, RoundedCornerShape(8.dp))
                            .pointerInput(pad) {
                                detectTapGestures(onPress = {
                                    latestOnDrum(latestTrackId, pad)
                                    tryAwaitRelease()
                                })
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(pad.shortLabel, color = c, fontSize = 13.sp, fontWeight = FontWeight.ExtraBold)
                            Text(pad.nameLabel, color = StudioColors.TextSecondary, fontSize = 8.5.sp, maxLines = 1)
                        }
                    }
                }
            }
        } else {
            // 2-octave playable FL Mobile touchscreen piano keyboard (14 white keys + 10 black keys)
            val whiteOffsets = listOf(0, 2, 4, 5, 7, 9, 11, 12, 14, 16, 17, 19, 21, 23)
            // (whiteKeyIndexBefore, semitoneOffset)
            val blackSpecs = listOf(
                0 to 1, 1 to 3, 3 to 6, 4 to 8, 5 to 10,
                7 to 13, 8 to 15, 10 to 18, 11 to 20, 12 to 22
            )
            val rootMidi = (baseOctave + 1) * 12

            BoxWithConstraints(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp, vertical = 3.dp)
            ) {
                val whiteW = maxWidth / whiteOffsets.size
                val blackW = whiteW * 0.64f
                val blackH = maxHeight * 0.60f

                // White keys row
                Row(modifier = Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                    whiteOffsets.forEach { off ->
                        val midi = rootMidi + off
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                .clip(RoundedCornerShape(bottomStart = 6.dp, bottomEnd = 6.dp))
                                .background(Color(0xFFECEFF4))
                                .border(0.5.dp, Color(0xFF94A3B8), RoundedCornerShape(bottomStart = 6.dp, bottomEnd = 6.dp))
                                .pointerInput(midi) {
                                    detectTapGestures(onPress = {
                                        val tid = latestTrackId
                                        latestOnNoteOn(tid, midi, latestPreset)
                                        try {
                                            tryAwaitRelease()
                                        } finally {
                                            latestOnNoteOff(tid, midi)
                                        }
                                    })
                                }
                                .padding(bottom = 5.dp),
                            contentAlignment = Alignment.BottomCenter
                        ) {
                            if (off % 12 == 0) {
                                Text(
                                    text = midiNoteName(midi),
                                    color = StudioColors.FlOrangeDark,
                                    fontSize = 9.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }

                // Black keys overlay
                blackSpecs.forEach { (whiteIdx, off) ->
                    val midi = rootMidi + off
                    val xOff = whiteW * (whiteIdx + 1) - (blackW / 2f)
                    Box(
                        modifier = Modifier
                            .offset(x = xOff)
                            .width(blackW)
                            .height(blackH)
                            .clip(RoundedCornerShape(bottomStart = 5.dp, bottomEnd = 5.dp))
                            .background(Color(0xFF171A21))
                            .border(1.dp, Color(0xFF3A414E), RoundedCornerShape(bottomStart = 5.dp, bottomEnd = 5.dp))
                            .pointerInput(midi) {
                                detectTapGestures(onPress = {
                                    val tid = latestTrackId
                                    latestOnNoteOn(tid, midi, latestPreset)
                                    try {
                                        tryAwaitRelease()
                                    } finally {
                                        latestOnNoteOff(tid, midi)
                                    }
                                })
                            }
                    )
                }
            }
        }
    }
}

@Composable
private fun DockSmallBtn(label: String, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(4.dp))
            .background(StudioColors.BgElevated)
            .border(1.dp, StudioColors.Border, RoundedCornerShape(4.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 7.dp, vertical = 2.dp)
    ) {
        Text(label, color = StudioColors.TextPrimary, fontSize = 9.sp, fontWeight = FontWeight.Bold)
    }
}
