package studio.shyntax.soundcraft.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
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
                    Icon(Icons.Default.Add, contentDescription = "Add Track", tint = StudioColors.NeonCyan)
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
            .width(110.dp)
            .fillMaxHeight()
            .clip(RoundedCornerShape(10.dp))
            .background(if (isSelected) StudioColors.BgElevated else StudioColors.BgPanel)
            .border(1.dp, if (isSelected) accent else StudioColors.Border, RoundedCornerShape(10.dp))
            .clickable(onClick = onSelect)
            .padding(8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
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
                color = if (track.inserts.isNotEmpty()) StudioColors.NeonCyan else StudioColors.TextMuted,
                fontSize = 10.sp,
                fontWeight = FontWeight.SemiBold
            )
        }

        // Reverb Send (touch-friendly custom bar, never clipped)
        Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("REV", color = StudioColors.TextMuted, fontSize = 8.sp)
                Text("${(track.sendReverb * 100).toInt()}%", color = StudioColors.TextSecondary, fontSize = 8.sp, fontFamily = FontFamily.Monospace)
            }
            CompactNeonBarSlider(
                value = track.sendReverb,
                valueRange = 0f..1f,
                accent = StudioColors.Teal,
                bipolar = false,
                onValueChange = onChangeSend
            )
        }

        // Pan (touch-friendly bipolar center bar)
        Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            val panLabel = when {
                track.pan < -0.05f -> "L${(-track.pan * 100).toInt()}"
                track.pan > 0.05f -> "R${(track.pan * 100).toInt()}"
                else -> "C"
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("PAN", color = StudioColors.TextMuted, fontSize = 8.sp)
                Text(panLabel, color = StudioColors.TextSecondary, fontSize = 8.sp, fontFamily = FontFamily.Monospace)
            }
            CompactNeonBarSlider(
                value = track.pan,
                valueRange = -1f..1f,
                accent = StudioColors.NeonCyan,
                bipolar = true,
                onValueChange = onChangePan
            )
        }

        // M / S buttons
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            MixerButton("M", track.muted, StudioColors.MuteBlue, Modifier.weight(1f), onToggleMute)
            MixerButton("S", track.solo, StudioColors.SoloAmber, Modifier.weight(1f), onToggleSolo)
        }

        // Custom Vertical Console Fader + LED Meter
        Row(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            VerticalConsoleFader(
                value = track.volumeDb,
                valueRange = -48f..6f,
                accent = accent,
                onValueChange = onChangeVolume,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .padding(vertical = 4.dp)
            )
            Spacer(Modifier.width(6.dp))
            LedMeterBar(level = peak, modifier = Modifier.width(12.dp).fillMaxHeight().padding(vertical = 6.dp))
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
            .width(118.dp)
            .fillMaxHeight()
            .clip(RoundedCornerShape(10.dp))
            .background(StudioColors.BgSurface)
            .border(1.dp, StudioColors.FlOrange.copy(alpha = 0.7f), RoundedCornerShape(10.dp))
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
        Text("MASTER", color = StudioColors.FlOrange, fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
        Text("Stereo Out 1-2", color = StudioColors.TextMuted, fontSize = 9.sp)
        MixerButton(if (muted) "MUTED" else "MUTE", muted, StudioColors.MuteBlue, Modifier.fillMaxWidth(), onToggleMute)
        Row(
            modifier = Modifier.weight(1f).fillMaxWidth(),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            VerticalConsoleFader(
                value = volumeDb,
                valueRange = -48f..6f,
                accent = StudioColors.FlOrange,
                onValueChange = onChangeVolume,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .padding(vertical = 4.dp)
            )
            Row(horizontalArrangement = Arrangement.spacedBy(3.dp), modifier = Modifier.fillMaxHeight().padding(vertical = 6.dp)) {
                LedMeterBar(level = peakL, modifier = Modifier.width(8.dp).fillMaxHeight())
                LedMeterBar(level = peakR, modifier = Modifier.width(8.dp).fillMaxHeight())
            }
        }
        Text(
            text = if (volumeDb <= -47.5f) "-∞ dB" else "%+.1f dB".format(volumeDb),
            color = StudioColors.FlOrange,
            fontFamily = FontFamily.Monospace,
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold
        )
    }
}

@Composable
private fun CompactNeonBarSlider(
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    accent: Color,
    bipolar: Boolean,
    onValueChange: (Float) -> Unit
) {
    val span = (valueRange.endInclusive - valueRange.start).coerceAtLeast(0.001f)
    val norm = ((value - valueRange.start) / span).coerceIn(0f, 1f)
    val latestOnChange by rememberUpdatedState(onValueChange)

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(18.dp)
            .pointerInput(valueRange) {
                detectTapGestures { pos ->
                    if (size.width > 0) {
                        val f = (pos.x / size.width.toFloat()).coerceIn(0f, 1f)
                        latestOnChange(valueRange.start + f * span)
                    }
                }
            }
            .pointerInput(valueRange) {
                detectHorizontalDragGestures { change, _ ->
                    change.consume()
                    if (size.width > 0) {
                        val f = (change.position.x / size.width.toFloat()).coerceIn(0f, 1f)
                        latestOnChange(valueRange.start + f * span)
                    }
                }
            }
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val barH = 8.dp.toPx()
            val top = (size.height - barH) / 2f
            val r = CornerRadius(barH / 2f, barH / 2f)
            drawRoundRect(StudioColors.BgCanvas, Offset(0f, top), Size(size.width, barH), r)
            if (bipolar) {
                val mid = size.width / 2f
                val x = size.width * norm
                val startX = minOf(mid, x)
                val fillW = kotlin.math.abs(x - mid).coerceAtLeast(2f)
                drawRoundRect(accent, Offset(startX, top), Size(fillW, barH), r)
            } else {
                drawRoundRect(accent, Offset(0f, top), Size((size.width * norm).coerceAtLeast(4f), barH), r)
            }
            val thumbX = (size.width * norm).coerceIn(3f, size.width - 3f)
            drawRoundRect(Color.White, Offset(thumbX - 2f, 2f), Size(4f, size.height - 4f), CornerRadius(2f, 2f))
        }
    }
}

@Composable
private fun VerticalConsoleFader(
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    accent: Color,
    onValueChange: (Float) -> Unit,
    modifier: Modifier = Modifier
) {
    val span = (valueRange.endInclusive - valueRange.start).coerceAtLeast(0.001f)
    val norm = ((value - valueRange.start) / span).coerceIn(0f, 1f)
    val latestOnChange by rememberUpdatedState(onValueChange)

    Box(
        modifier = modifier
            .pointerInput(valueRange) {
                detectTapGestures { pos ->
                    if (size.height > 0) {
                        val f = (1f - (pos.y / size.height.toFloat())).coerceIn(0f, 1f)
                        latestOnChange(valueRange.start + f * span)
                    }
                }
            }
            .pointerInput(valueRange) {
                detectVerticalDragGestures { change, _ ->
                    change.consume()
                    if (size.height > 0) {
                        val f = (1f - (change.position.y / size.height.toFloat())).coerceIn(0f, 1f)
                        latestOnChange(valueRange.start + f * span)
                    }
                }
            }
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val cx = size.width / 2f
            val trackW = 6.dp.toPx()
            val padY = 10.dp.toPx()
            val usableH = (size.height - padY * 2f).coerceAtLeast(16f)

            // Scale tick marks
            for (t in 0..6) {
                val ty = padY + usableH * (t / 6f)
                drawLine(
                    color = StudioColors.BorderLight.copy(alpha = 0.45f),
                    start = Offset(cx - 14.dp.toPx(), ty),
                    end = Offset(cx - 6.dp.toPx(), ty),
                    strokeWidth = 1f
                )
                drawLine(
                    color = StudioColors.BorderLight.copy(alpha = 0.45f),
                    start = Offset(cx + 6.dp.toPx(), ty),
                    end = Offset(cx + 14.dp.toPx(), ty),
                    strokeWidth = 1f
                )
            }

            // Recessed slot
            drawRoundRect(
                color = StudioColors.BgCanvas,
                topLeft = Offset(cx - trackW / 2f, padY),
                size = Size(trackW, usableH),
                cornerRadius = CornerRadius(trackW / 2f, trackW / 2f)
            )

            // Active level fill
            val thumbY = padY + usableH * (1f - norm)
            drawRoundRect(
                brush = Brush.verticalGradient(listOf(accent, accent.copy(alpha = 0.4f))),
                topLeft = Offset(cx - trackW / 2f, thumbY),
                size = Size(trackW, (padY + usableH - thumbY).coerceAtLeast(0f)),
                cornerRadius = CornerRadius(trackW / 2f, trackW / 2f)
            )

            // FL Studio graphite fader cap
            val capW = 28.dp.toPx()
            val capH = 14.dp.toPx()
            drawRoundRect(
                color = StudioColors.BgElevated,
                topLeft = Offset(cx - capW / 2f, thumbY - capH / 2f),
                size = Size(capW, capH),
                cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx())
            )
            drawLine(
                color = Color.White,
                start = Offset(cx - capW * 0.36f, thumbY),
                end = Offset(cx + capW * 0.36f, thumbY),
                strokeWidth = 2f
            )
        }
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
            color = if (active) Color(0xFF171A1F) else StudioColors.TextSecondary,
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
            .background(StudioColors.BgCanvas)
            .padding(2.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        for (i in segments - 1 downTo 0) {
            val threshold = (i + 1).toFloat() / segments
            val lit = clamped >= threshold
            val segColor = when {
                i >= 13 -> StudioColors.MeterRed
                i >= 10 -> StudioColors.MeterYellow
                else -> StudioColors.MeterGreen
            }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .clip(RoundedCornerShape(1.dp))
                    .background(if (lit) segColor else StudioColors.BgControl)
            )
        }
    }
}
