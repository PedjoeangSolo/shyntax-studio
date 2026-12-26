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
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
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
import studio.shyntax.soundcraft.model.DrumPadInfo
import studio.shyntax.soundcraft.model.DrumPattern
import studio.shyntax.soundcraft.model.Session
import studio.shyntax.soundcraft.model.Track
import studio.shyntax.soundcraft.model.TrackType
import studio.shyntax.soundcraft.ui.theme.StudioColors

@Composable
fun DrumSequencerView(
    session: Session,
    selectedTrack: Track?,
    selectedClip: Clip?,
    activeStep: Int,
    onSelectClip: (String, String) -> Unit,
    onToggleStep: (String, String, Int, Int) -> Unit,
    onClear: (String, String) -> Unit,
    onLoadPreset: (String, String, String) -> Unit,
    onTriggerPad: (String, DrumPadInfo) -> Unit
) {
    val drumTrack = if (selectedTrack?.type == TrackType.DRUM) {
        selectedTrack
    } else {
        session.tracks.firstOrNull { it.type == TrackType.DRUM }
    }
    val clip = if (selectedClip != null && drumTrack?.clips?.any { it.id == selectedClip.id } == true) {
        selectedClip
    } else {
        drumTrack?.clips?.firstOrNull()
    }

    if (drumTrack == null || clip == null) {
        Box(
            modifier = Modifier.fillMaxSize().background(StudioColors.BgCanvas),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = "Tambahkan track Drums untuk menggunakan Step Sequencer & Drum Pads.",
                color = StudioColors.TextSecondary,
                fontSize = 13.sp
            )
        }
        return
    }

    val pattern = clip.drumPattern ?: DrumPattern.empty()
    val latestTrackId by rememberUpdatedState(drumTrack.id)
    val latestOnTrigger by rememberUpdatedState(onTriggerPad)

    Row(
        modifier = Modifier
            .fillMaxSize()
            .background(StudioColors.BgCanvas)
            .padding(8.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // Left: 16-Step Sequencer
        Column(
            modifier = Modifier
                .weight(1.75f)
                .fillMaxHeight()
                .clip(RoundedCornerShape(10.dp))
                .background(StudioColors.BgPanel)
                .border(1.dp, StudioColors.Border, RoundedCornerShape(10.dp))
                .padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            // Header + Clip switcher + Presets
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = drumTrack.name,
                    color = StudioColors.TextPrimary,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold
                )
                drumTrack.clips.forEach { c ->
                    val sel = c.id == clip.id
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(5.dp))
                            .background(if (sel) StudioColors.NeonViolet.copy(alpha = 0.28f) else StudioColors.BgControl)
                            .border(1.dp, if (sel) StudioColors.NeonCyan else StudioColors.Border, RoundedCornerShape(5.dp))
                            .clickable { onSelectClip(drumTrack.id, c.id) }
                            .padding(horizontal = 8.dp, vertical = 4.dp)
                    ) {
                        Text(
                            text = c.name,
                            color = if (sel) Color.White else StudioColors.TextSecondary,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
                Box(Modifier.width(1.dp).height(18.dp).background(StudioColors.Border))
                listOf("Basic", "House", "Trap").forEach { p ->
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(5.dp))
                            .background(StudioColors.BgControl)
                            .border(1.dp, StudioColors.Border, RoundedCornerShape(5.dp))
                            .clickable { onLoadPreset(drumTrack.id, clip.id, p) }
                            .padding(horizontal = 8.dp, vertical = 4.dp)
                    ) {
                        Text(p, color = StudioColors.NeonCyan, fontSize = 10.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(5.dp))
                        .background(StudioColors.RecordRed.copy(alpha = 0.2f))
                        .border(1.dp, StudioColors.RecordRed, RoundedCornerShape(5.dp))
                        .clickable { onClear(drumTrack.id, clip.id) }
                        .padding(horizontal = 8.dp, vertical = 4.dp)
                ) {
                    Text("Clear", color = StudioColors.RecordRed, fontSize = 10.sp, fontWeight = FontWeight.SemiBold)
                }
            }

            // Step numbers row
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Spacer(Modifier.width(74.dp))
                for (s in 0..15) {
                    val isCurrent = s == activeStep
                    Box(
                        modifier = Modifier.weight(1f),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "${s + 1}",
                            color = when {
                                isCurrent -> StudioColors.NeonCyan
                                s % 4 == 0 -> StudioColors.TextPrimary
                                else -> StudioColors.TextMuted
                            },
                            fontSize = 9.sp,
                            fontFamily = FontFamily.Monospace,
                            fontWeight = if (isCurrent || s % 4 == 0) FontWeight.Bold else FontWeight.Normal
                        )
                    }
                }
            }

            // 8 instrument rows
            Column(
                modifier = Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                DrumPadInfo.entries.forEach { pad ->
                    val padColor = Color(pad.colorHex)
                    Row(
                        modifier = Modifier.fillMaxWidth().height(34.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .width(72.dp)
                                .fillMaxHeight()
                                .clip(RoundedCornerShape(5.dp))
                                .background(StudioColors.BgSurface)
                                .border(1.dp, padColor.copy(alpha = 0.5f), RoundedCornerShape(5.dp))
                                .clickable { onTriggerPad(drumTrack.id, pad) }
                                .padding(horizontal = 6.dp),
                            contentAlignment = Alignment.CenterStart
                        ) {
                            Text(
                                text = pad.nameLabel,
                                color = padColor,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1
                            )
                        }

                        for (s in 0..15) {
                            val active = pattern.isActive(pad.index, s)
                            val isPlayhead = s == activeStep
                            val beatGroupBg = if ((s / 4) % 2 == 0) Color(0xFF1A1F3C) else Color(0xFF12162C)
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxHeight()
                                    .clip(RoundedCornerShape(4.dp))
                                    .background(if (active) padColor else beatGroupBg)
                                    .border(
                                        width = if (isPlayhead) 2.dp else 1.dp,
                                        color = when {
                                            isPlayhead -> Color.White
                                            active -> padColor
                                            else -> StudioColors.Border
                                        },
                                        shape = RoundedCornerShape(4.dp)
                                    )
                                    .clickable {
                                        onToggleStep(drumTrack.id, clip.id, pad.index, s)
                                        if (!active) onTriggerPad(drumTrack.id, pad)
                                    }
                            )
                        }
                    }
                }
            }
        }

        // Right: Playable 2x4 Drum Pads
        Column(
            modifier = Modifier
                .weight(0.95f)
                .fillMaxHeight()
                .clip(RoundedCornerShape(10.dp))
                .background(StudioColors.BgPanel)
                .border(1.dp, StudioColors.Border, RoundedCornerShape(10.dp))
                .padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = "LIVE PADS",
                color = StudioColors.TextMuted,
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 1.sp
            )
            val rows = DrumPadInfo.entries.chunked(2)
            rows.forEach { pair ->
                Row(
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    pair.forEach { pad ->
                        val c = Color(pad.colorHex)
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                .clip(RoundedCornerShape(10.dp))
                                .background(c.copy(alpha = 0.22f))
                                .border(1.5.dp, c, RoundedCornerShape(10.dp))
                                .pointerInput(pad) {
                                    detectTapGestures(onPress = {
                                        latestOnTrigger(latestTrackId, pad)
                                        tryAwaitRelease()
                                    })
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text(
                                    text = pad.shortLabel,
                                    color = c,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    letterSpacing = 1.sp
                                )
                                Text(
                                    text = pad.nameLabel,
                                    color = StudioColors.TextSecondary,
                                    fontSize = 9.sp
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
