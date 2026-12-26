package studio.shyntax.soundcraft.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.Icon
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.layout
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import studio.shyntax.soundcraft.model.Session
import studio.shyntax.soundcraft.model.Track
import studio.shyntax.soundcraft.ui.theme.StudioColors

@Composable
fun MixWindow(
    session: Session,
    trackPeaks: Map<String, Float>,
    masterLeft: Float,
    masterRight: Float,
    selectedTrackId: String?,
    onSelectTrack: (String) -> Unit,
    onOpenFx: (String) -> Unit,
    onChangeVolume: (String, Float) -> Unit,
    onChangePan: (String, Float) -> Unit,
    onChangeReverbSend: (String, Float) -> Unit,
    onToggleMute: (String) -> Unit,
    onToggleSolo: (String) -> Unit,
    onChangeMasterVolume: (Float) -> Unit,
    onToggleMasterMute: () -> Unit,
    onAddTrack: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxSize()
            .background(StudioColors.BgCanvas)
            .padding(8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // Scrollable Channel Strips
        Row(
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            session.tracks.forEach { track ->
                ChannelStrip(
                    track = track,
                    peak = trackPeaks[track.id] ?: 0f,
                    isSelected = track.id == selectedTrackId,
                    onSelect = { onSelectTrack(track.id) },
                    onOpenFx = { onOpenFx(track.id) },
                    onChangeVolume = { onChangeVolume(track.id, it) },
                    onChangePan = { onChangePan(track.id, it) },
                    onChangeSend = { onChangeReverbSend(track.id, it) },
                    onToggleMute = { onToggleMute(track.id) },
                    onToggleSolo = { onToggleSolo(track.id) }
                )
            }

            // Add track button strip
            Box(
                modifier = Modifier
                    .width(64.dp)
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(10.dp))
                    .background(StudioColors.BgPanel)
                    .border(1.dp, StudioColors.Border, RoundedCornerShape(10.dp))
                    .clickable(onClick = onAddTrack),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(Icons.Default.Add, contentDescription = "Add Track", tint = StudioColors.Teal)
                    Spacer(Modifier.height(4.dp))
                    Text("Track", color = StudioColors.TextSecondary, fontSize = 10.sp)
                }
            }
        }

        // Pinned Master Fader Strip
        MasterStrip(
            volumeDb = session.masterVolumeDb,
            muted = session.masterMuted,
            peakL = masterLeft,
            peakR = masterRight,
            onChangeVolume = onChangeMasterVolume,
            onToggleMute = onToggleMasterMute
        )
    }
}

@Composable
private fun ChannelStrip(
    track: Track,
    peak: Float,
    isSelected: Boolean,
    onSelect: () -> Unit,
    onOpenFx: () -> Unit,
    onChangeVolume: (Float) -> Unit,
    onChangePan: (Float) -> Unit,
    onChangeSend: (Float) -> Unit,
    onToggleMute: () -> Unit,
    onToggleSolo: () -> Unit
) {
    val accent = Color(track.colorHex)
    Column(
        modifier = Modifier
            .width(106.dp)
            .fillMaxHeight()
            .clip(RoundedCornerShape(10.dp))
            .background(if (isSelected) StudioColors.BgElevated else StudioColors.BgPanel)
            .border(1.dp, if (isSelected) accent else StudioColors.Border, RoundedCornerShape(10.dp))
            .clickable(onClick = onSelect)
            .padding(8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        // Color bar + Track name
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(4.dp)
                .clip(RoundedCornerShape(2.dp))
                .background(accent)
        )
        Text(
            text = track.name,
            color = StudioColors.TextPrimary,
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )

        // FX Inserts Pill
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(5.dp))
                .background(StudioColors.BgSurface)
                .border(1.dp, StudioColors.Border, RoundedCornerShape(5.dp))
                .clickable(onClick = onOpenFx)
                .padding(vertical = 4.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = "FX (${track.inserts.count { !it.bypassed }})",
                color = if (track.inserts.isNotEmpty()) StudioColors.Teal else StudioColors.TextMuted,
                fontSize = 10.sp,
                fontWeight = FontWeight.SemiBold
            )
        }

        // Reverb Send
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("REV", color = StudioColors.TextMuted, fontSize = 8.sp)
                Text("${(track.sendReverb * 100).toInt()}%", color = StudioColors.TextSecondary, fontSize = 8.sp, fontFamily = FontFamily.Monospace)
            }
            Slider(
                value = track.sendReverb,
                onValueChange = onChangeSend,
                valueRange = 0f..1f,
                colors = SliderDefaults.colors(thumbColor = StudioColors.Teal, activeTrackColor = StudioColors.Teal),
                modifier = Modifier.height(16.dp)
            )
        }

        // Pan
        Column(modifier = Modifier.fillMaxWidth()) {
            val panLabel = when {
                track.pan < -0.05f -> "L${(-track.pan * 100).toInt()}"
                track.pan > 0.05f -> "R${(track.pan * 100).toInt()}"
                else -> "C"
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("PAN", color = StudioColors.TextMuted, fontSize = 8.sp)
                Text(panLabel, color = StudioColors.TextSecondary, fontSize = 8.sp, fontFamily = FontFamily.Monospace)
            }
            Slider(
                value = track.pan,
                onValueChange = onChangePan,
                valueRange = -1f..1f,
                colors = SliderDefaults.colors(thumbColor = StudioColors.TextPrimary, activeTrackColor = StudioColors.BorderLight),
                modifier = Modifier.height(16.dp)
            )
        }

        // M / S buttons
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            MixerButton("M", track.muted, StudioColors.MuteBlue, Modifier.weight(1f), onToggleMute)
            MixerButton("S", track.solo, StudioColors.SoloAmber, Modifier.weight(1f), onToggleSolo)
        }

        // Vertical Fader + LED Meter
        Row(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(modifier = Modifier.weight(1f).fillMaxHeight(), contentAlignment = Alignment.Center) {
                VerticalSlider(
                    value = track.volumeDb,
                    onValueChange = onChangeVolume,
                    valueRange = -48f..6f,
                    color = accent
                )
            }
            Spacer(Modifier.width(6.dp))
            LedMeterBar(level = peak, modifier = Modifier.width(12.dp).fillMaxHeight().padding(vertical = 8.dp))
        }

        // dB readout
        Text(
            text = if (track.volumeDb <= -47.5f) "-∞ dB" else "%+.1f dB".format(track.volumeDb),
            color = StudioColors.TextPrimary,
            fontFamily = FontFamily.Monospace,
            fontSize = 10.sp,
            fontWeight = FontWeight.SemiBold
        )
    }
}

@Composable
private fun MasterStrip(
    volumeDb: Float,
    muted: Boolean,
    peakL: Float,
    peakR: Float,
    onChangeVolume: (Float) -> Unit,
    onToggleMute: () -> Unit
) {
    Column(
        modifier = Modifier
            .width(114.dp)
            .fillMaxHeight()
            .clip(RoundedCornerShape(10.dp))
            .background(Color(0xFF141834))
            .border(1.dp, StudioColors.NeonCyan.copy(alpha = 0.6f), RoundedCornerShape(10.dp))
            .padding(8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(4.dp)
                .clip(RoundedCornerShape(2.dp))
                .background(StudioColors.PrimaryGradient)
        )
        Text("MASTER", color = StudioColors.NeonCyan, fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
        Text("Stereo Out 1-2", color = StudioColors.TextMuted, fontSize = 9.sp)
        MixerButton(if (muted) "MUTED" else "MUTE", muted, StudioColors.MuteBlue, Modifier.fillMaxWidth(), onToggleMute)
        Row(
            modifier = Modifier.weight(1f).fillMaxWidth(),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(modifier = Modifier.weight(1f).fillMaxHeight(), contentAlignment = Alignment.Center) {
                VerticalSlider(
                    value = volumeDb,
                    onValueChange = onChangeVolume,
                    valueRange = -48f..6f,
                    color = StudioColors.NeonCyan
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(3.dp), modifier = Modifier.fillMaxHeight().padding(vertical = 8.dp)) {
                LedMeterBar(level = peakL, modifier = Modifier.width(8.dp).fillMaxHeight())
                LedMeterBar(level = peakR, modifier = Modifier.width(8.dp).fillMaxHeight())
            }
        }
        Text(
            text = if (volumeDb <= -47.5f) "-∞ dB" else "%+.1f dB".format(volumeDb),
            color = StudioColors.NeonCyan,
            fontFamily = FontFamily.Monospace,
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold
        )
    }
}

@Composable
private fun MixerButton(label: String, active: Boolean, color: Color, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Box(
        modifier = modifier
            .height(26.dp)
            .clip(RoundedCornerShape(5.dp))
            .background(if (active) color else StudioColors.BgControl)
            .border(1.dp, if (active) color else StudioColors.Border, RoundedCornerShape(5.dp))
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            color = if (active) Color(0xFF070A16) else StudioColors.TextSecondary,
            fontSize = 10.sp,
            fontWeight = FontWeight.Bold
        )
    }
}

@Composable
fun LedMeterBar(level: Float, modifier: Modifier = Modifier) {
    val segments = 16
    val clamped = level.coerceIn(0f, 1.1f)
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(3.dp))
            .background(Color(0xFF080A18))
            .padding(2.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        for (i in segments - 1 downTo 0) {
            val threshold = (i + 1).toFloat() / segments
            val lit = clamped >= threshold
            val segColor = when {
                i >= 13 -> StudioColors.MeterRed
                i >= 10 -> StudioColors.MeterYellow
                else -> StudioColors.NeonCyan
            }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .clip(RoundedCornerShape(1.dp))
                    .background(if (lit) segColor else Color(0xFF1A1F3D))
            )
        }
    }
}

@Composable
private fun VerticalSlider(
    value: Float,
    onValueChange: (Float) -> Unit,
    valueRange: ClosedFloatingPointRange<Float>,
    color: Color
) {
    Slider(
        value = value,
        onValueChange = onValueChange,
        valueRange = valueRange,
        colors = SliderDefaults.colors(
            thumbColor = color,
            activeTrackColor = color,
            inactiveTrackColor = StudioColors.BgCanvas
        ),
        modifier = Modifier
            .graphicsLayer {
                rotationZ = 270f
                transformOrigin = TransformOrigin(0.5f, 0.5f)
            }
            .layout { measurable, constraints ->
                val placeable = measurable.measure(
                    Constraints(
                        minWidth = constraints.minHeight,
                        maxWidth = constraints.maxHeight,
                        minHeight = constraints.minWidth,
                        maxHeight = constraints.maxHeight
                    )
                )
                layout(placeable.height, placeable.width) {
                    placeable.place(
                        x = (placeable.height - placeable.width) / 2,
                        y = (placeable.width - placeable.height) / 2
                    )
                }
            }
            .padding(horizontal = 4.dp)
    )
}
