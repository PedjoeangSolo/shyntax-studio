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
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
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

/**
 * FL Studio Mobile-style 16-Step Channel Rack Sequencer:
 * - Signature alternating 4-step Slate & Burgundy/Maroon buttons
 * - Real-time Swing slider (0%..50%) forwarded directly to the Rust sequencer
 * - 5 one-tap drum groove presets + responsive 2x4 MPC live pads
 */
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
    onChangeSwing: (Float) -> Unit,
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
            modifier = Modifier
                .fillMaxSize()
                .background(StudioColors.BgCanvas),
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
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // Left: Classic FL Studio Mobile 16-Step Sequencer
        Column(
            modifier = Modifier
                .weight(1.8f)
                .fillMaxHeight()
                .clip(RoundedCornerShape(8.dp))
                .background(StudioColors.BgPanel)
                .border(1.dp, StudioColors.Border, RoundedCornerShape(8.dp))
                .padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            // Header: Track + Clips + Swing + Presets + Clear
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = drumTrack.name.uppercase(),
                    color = StudioColors.FlOrange,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.ExtraBold,
                    letterSpacing = 0.6.sp
                )
                drumTrack.clips.forEach { c ->
                    val sel = c.id == clip.id
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(5.dp))
                            .background(if (sel) StudioColors.FlOrange else StudioColors.BgControl)
                            .border(
                                1.dp,
                                if (sel) StudioColors.FlOrange else StudioColors.Border,
                                RoundedCornerShape(5.dp)
                            )
                            .clickable { onSelectClip(drumTrack.id, c.id) }
                            .padding(horizontal = 8.dp, vertical = 4.dp)
                    ) {
                        Text(
                            text = c.name,
                            color = if (sel) Color(0xFF1A0D02) else StudioColors.TextSecondary,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }

                Box(Modifier.width(1.dp).height(18.dp).background(StudioColors.Border))

                // FL Swing Knob / Slider (0%..50%)
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(StudioColors.BgSurface)
                        .border(1.dp, StudioColors.Border, RoundedCornerShape(6.dp))
                        .padding(horizontal = 8.dp, vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = "SWING ${(session.swing * 100).toInt()}%",
                        color = StudioColors.TextPrimary,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 9.5.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Slider(
                        value = session.swing.coerceIn(0f, 0.5f),
                        onValueChange = onChangeSwing,
                        valueRange = 0f..0.5f,
                        modifier = Modifier.width(86.dp).height(22.dp),
                        colors = SliderDefaults.colors(
                            thumbColor = StudioColors.FlOrange,
                            activeTrackColor = StudioColors.FlOrange,
                            inactiveTrackColor = StudioColors.BgCanvas
                        )
                    )
                }

                Box(Modifier.width(1.dp).height(18.dp).background(StudioColors.Border))

                listOf("Basic", "House", "Trap", "EDM", "Boom-Bap").forEach { p ->
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(5.dp))
                            .background(StudioColors.BgControl)
                            .border(1.dp, StudioColors.Border, RoundedCornerShape(5.dp))
                            .clickable { onLoadPreset(drumTrack.id, clip.id, p) }
                            .padding(horizontal = 8.dp, vertical = 4.dp)
                    ) {
                        Text(
                            text = p,
                            color = StudioColors.TextPrimary,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(5.dp))
                        .background(StudioColors.RecordRed.copy(alpha = 0.18f))
                        .border(1.dp, StudioColors.RecordRed.copy(alpha = 0.7f), RoundedCornerShape(5.dp))
                        .clickable { onClear(drumTrack.id, clip.id) }
                        .padding(horizontal = 8.dp, vertical = 4.dp)
                ) {
                    Text(
                        text = "Clear",
                        color = StudioColors.RecordRed,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            // Step numbers + LED playhead strip
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                Spacer(Modifier.width(76.dp))
                for (s in 0..15) {
                    val isCurrent = s == activeStep
                    Column(
                        modifier = Modifier.weight(1f),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Text(
                            text = "${s + 1}",
                            color = when {
                                isCurrent -> StudioColors.FlOrange
                                s % 4 == 0 -> StudioColors.TextPrimary
                                else -> StudioColors.TextMuted
                            },
                            fontSize = 8.5.sp,
                            fontFamily = FontFamily.Monospace,
                            fontWeight = if (isCurrent || s % 4 == 0) FontWeight.Bold else FontWeight.Normal
                        )
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(3.dp)
                                .clip(RoundedCornerShape(2.dp))
                                .background(if (isCurrent) StudioColors.FlOrange else StudioColors.BgSurface)
                        )
                    }
                }
            }

            // 8 Drum Channel Rows with FL alternating 4-step Slate & Maroon buttons
            Column(
                modifier = Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                DrumPadInfo.entries.forEach { pad ->
                    val padColor = Color(pad.colorHex)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(34.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        // Channel button
                        Row(
                            modifier = Modifier
                                .width(76.dp)
                                .fillMaxHeight()
                                .clip(RoundedCornerShape(5.dp))
                                .background(StudioColors.BgSurface)
                                .border(1.dp, StudioColors.Border, RoundedCornerShape(5.dp))
                                .clickable { onTriggerPad(drumTrack.id, pad) }
                                .padding(horizontal = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .width(4.dp)
                                    .height(18.dp)
                                    .clip(RoundedCornerShape(2.dp))
                                    .background(padColor)
                            )
                            Text(
                                text = pad.nameLabel,
                                color = StudioColors.TextPrimary,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1
                            )
                        }

                        // 16 FL Studio-style step buttons (4 Slate, 4 Maroon, 4 Slate, 4 Maroon)
                        for (s in 0..15) {
                            val active = pattern.isActive(pad.index, s)
                            val isPlayhead = s == activeStep
                            val flGroupBg = if ((s / 4) % 2 == 0) {
                                StudioColors.FlStepSlate
                            } else {
                                StudioColors.FlStepMaroon
                            }
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxHeight()
                                    .clip(RoundedCornerShape(4.dp))
                                    .background(if (active) StudioColors.FlOrange else flGroupBg)
                                    .border(
                                        width = if (isPlayhead) 1.75.dp else 0.75.dp,
                                        color = when {
                                            isPlayhead -> Color.White
                                            active -> Color(0xFFFFC187)
                                            else -> StudioColors.Border
                                        },
                                        shape = RoundedCornerShape(4.dp)
                                    )
                                    .clickable {
                                        onToggleStep(drumTrack.id, clip.id, pad.index, s)
                                        if (!active) onTriggerPad(drumTrack.id, pad)
                                    },
                                contentAlignment = Alignment.BottomCenter
                            ) {
                                // Subtle bottom LED indicator bar matching drum channel color
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth(0.65f)
                                        .height(3.dp)
                                        .padding(bottom = 1.dp)
                                        .clip(RoundedCornerShape(1.dp))
                                        .background(
                                            if (active) Color.White.copy(alpha = 0.9f)
                                            else padColor.copy(alpha = 0.25f)
                                        )
                                )
                            }
                        }
                    }
                }
            }
        }

        // Right: Playable 2x4 MPC Drum Pads
        Column(
            modifier = Modifier
                .weight(0.88f)
                .fillMaxHeight()
                .clip(RoundedCornerShape(8.dp))
                .background(StudioColors.BgPanel)
                .border(1.dp, StudioColors.Border, RoundedCornerShape(8.dp))
                .padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = "MPC DRUM PADS",
                color = StudioColors.FlOrange,
                fontSize = 10.sp,
                fontWeight = FontWeight.ExtraBold,
                letterSpacing = 1.sp
            )
            val rows = DrumPadInfo.entries.chunked(2)
            rows.forEach { pair ->
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    pair.forEach { pad ->
                        val c = Color(pad.colorHex)
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                .clip(RoundedCornerShape(8.dp))
                                .background(StudioColors.BgSurface)
                                .border(1.5.dp, c, RoundedCornerShape(8.dp))
                                .pointerInput(pad) {
                                    detectTapGestures(onPress = {
                                        latestOnTrigger(latestTrackId, pad)
                                        tryAwaitRelease()
                                    })
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Box(
                                    modifier = Modifier
                                        .width(24.dp)
                                        .height(3.dp)
                                        .clip(RoundedCornerShape(2.dp))
                                        .background(c)
                                )
                                Spacer(Modifier.height(6.dp))
                                Text(
                                    text = pad.shortLabel,
                                    color = StudioColors.TextPrimary,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    letterSpacing = 1.sp
                                )
                                Text(
                                    text = pad.nameLabel,
                                    color = c,
                                    fontSize = 9.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
