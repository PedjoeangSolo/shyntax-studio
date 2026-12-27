package studio.shyntax.soundcraft.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.platform.testTag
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
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.BookmarkAdd
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.ContentCut
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Piano
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material.icons.filled.ZoomIn
import androidx.compose.material.icons.filled.ZoomOut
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
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import studio.shyntax.soundcraft.model.Clip
import studio.shyntax.soundcraft.model.EditMode
import studio.shyntax.soundcraft.model.EditTool
import studio.shyntax.soundcraft.model.Session
import studio.shyntax.soundcraft.model.SynthPreset
import studio.shyntax.soundcraft.model.Track
import studio.shyntax.soundcraft.model.TrackType
import studio.shyntax.soundcraft.ui.theme.StudioColors
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.sin

private val TRACK_HEADER_WIDTH = 162.dp
private val TRACK_ROW_HEIGHT = 86.dp
private val RULER_HEIGHT = 34.dp

@Composable
fun EditWindow(
    session: Session,
    playheadBeat: Float,
    trackPeaks: Map<String, Float>,
    selectedTrackId: String?,
    selectedClipId: String?,
    editMode: EditMode,
    editTool: EditTool,
    pixelsPerBeat: Float,
    onSelectTrack: (String) -> Unit,
    onSelectClip: (String, String) -> Unit,
    onOpenClipEditor: (Track, Clip) -> Unit,
    onSeekBeat: (Float) -> Unit,
    onToggleMute: (String) -> Unit,
    onToggleSolo: (String) -> Unit,
    onToggleRec: (String) -> Unit,
    onChangeVolume: (String, Float) -> Unit,
    onDeleteTrack: (String) -> Unit,
    onAddClipAt: (String, Float) -> Unit,
    onDeleteClip: (String, String) -> Unit,
    onSplitAtPlayhead: () -> Unit,
    onSplitClipAtBeat: (String, String, Float) -> Unit,
    onDuplicateClip: () -> Unit,
    onAddMarker: () -> Unit,
    onAddTrack: () -> Unit,
    onImportWav: () -> Unit,
    onSelectMode: (EditMode) -> Unit,
    onSelectTool: (EditTool) -> Unit,
    onZoom: (Float) -> Unit
) {
    val zoom by rememberUpdatedState(onZoom)
    val currentScale by rememberUpdatedState(pixelsPerBeat)
    val hScroll = rememberScrollState()
    val vScroll = rememberScrollState()
    val totalBeats = maxOf(session.lengthBeats, 24f)
    val timelineWidthDp = (totalBeats * pixelsPerBeat).dp

    Column(modifier = Modifier.fillMaxSize().background(StudioColors.BgCanvas)) {
        // Neon Glass Edit Toolbar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(42.dp)
                .background(StudioColors.BgPanel)
                .border(0.5.dp, StudioColors.Border)
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            // Modes (Grid / Slip / Shuffle)
            EditMode.entries.forEach { mode ->
                val sel = mode == editMode
                NeonToolbarChip(
                    label = mode.label,
                    selected = sel,
                    borderBrush = StudioColors.PrimaryGradient,
                    selectedBg = StudioColors.Accent.copy(alpha = 0.2f),
                    selectedText = StudioColors.Accent,
                    onClick = { onSelectMode(mode) }
                )
            }

            Box(
                Modifier
                    .width(1.dp)
                    .height(20.dp)
                    .background(StudioColors.BorderLight)
            )

            // Tools (Smart / Draw / Split / Erase)
            EditTool.entries.forEach { tool ->
                val sel = tool == editTool
                NeonToolbarChip(
                    label = tool.label,
                    selected = sel,
                    borderBrush = StudioColors.SmartToolBorderGradient,
                    selectedBg = StudioColors.Accent.copy(alpha = 0.22f),
                    selectedText = Color.White,
                    onClick = { onSelectTool(tool) }
                )
            }

            Box(Modifier.width(1.dp).height(20.dp).background(StudioColors.Border))

            GlassIconAction(Icons.Default.ContentCut, "Split", onSplitAtPlayhead)
            GlassIconAction(Icons.Default.ContentCopy, "Dup", onDuplicateClip)
            GlassIconAction(Icons.Default.BookmarkAdd, "Mark", onAddMarker)

            Spacer(Modifier.width(8.dp))

            GlassIconAction(Icons.Default.UploadFile, "Import", onImportWav)
            GlassIconAction(Icons.Default.ZoomOut, "Zoom Out") { onZoom(0.8f) }
            GlassIconAction(Icons.Default.ZoomIn, "Zoom In") { onZoom(1.25f) }

            // Mint + Track CTA
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(7.dp))
                    .background(StudioColors.PrimaryGradient)
                    .clickable(onClick = onAddTrack)
                    .padding(horizontal = 11.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Icon(Icons.Default.Add, contentDescription = "New Track", tint = Color(0xFF101124), modifier = Modifier.size(14.dp))
                Text("Track", color = Color(0xFF101124), fontSize = 11.sp, fontWeight = FontWeight.ExtraBold)
            }
        }

        // Ruler Row
        Row(modifier = Modifier.fillMaxWidth().height(RULER_HEIGHT)) {
            Box(
                modifier = Modifier
                    .width(TRACK_HEADER_WIDTH)
                    .fillMaxHeight()
                    .background(StudioColors.BgSurface)
                    .border(0.5.dp, StudioColors.Border)
                    .padding(horizontal = 12.dp),
                contentAlignment = Alignment.CenterStart
            ) {
                Text(
                    text = "CHANNELS (${session.tracks.size})",
                    color = StudioColors.TextSecondary,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 0.8.sp
                )
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .height(1.dp)
                        .background(StudioColors.Accent.copy(alpha = 0.55f))
                )
            }

            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .horizontalScroll(hScroll)
                    .background(StudioColors.BgPanel)
                    .border(0.5.dp, StudioColors.Border)
            ) {
                Box(
                    modifier = Modifier
                        .width(timelineWidthDp)
                        .fillMaxHeight()
                        .pointerInput(pixelsPerBeat) {
                            detectTapGestures { offset ->
                                val beat = offset.x / (pixelsPerBeat * density)
                                onSeekBeat(beat)
                            }
                        }
                ) {
                    // Mint loop range bar along top of ruler
                    if (session.loopEnabled && session.loopEndBeat > session.loopStartBeat) {
                        Box(
                            modifier = Modifier
                                .offset(x = (session.loopStartBeat * pixelsPerBeat).dp)
                                .width(((session.loopEndBeat - session.loopStartBeat) * pixelsPerBeat).dp)
                                .height(4.dp)
                                .background(StudioColors.PrimaryGradient)
                        )
                    }
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val ppbPx = pixelsPerBeat * density
                        val total = totalBeats.toInt()
                        for (b in 0..total) {
                            val x = b * ppbPx
                            val isBar = b % session.timeSigNumerator == 0
                            drawLine(
                                color = if (isBar) StudioColors.BorderLight else StudioColors.Border.copy(alpha = 0.5f),
                                start = Offset(x, if (isBar) 6f else size.height * 0.6f),
                                end = Offset(x, size.height),
                                strokeWidth = if (isBar) 1.6f else 1f
                            )
                        }
                    }
                    val totalBars = (totalBeats / session.timeSigNumerator).toInt()
                    for (bar in 0..totalBars) {
                        val xDp = (bar * session.timeSigNumerator * pixelsPerBeat + 5f).dp
                        Text(
                            text = "${bar + 1}",
                            color = StudioColors.TextMuted,
                            fontFamily = FontFamily.Monospace,
                            fontSize = 10.sp,
                            modifier = Modifier.offset(x = xDp, y = 7.dp)
                        )
                    }
                    // Colored Marker badges
                    session.markers.forEach { m ->
                        val badgeColor = when {
                            m.name.equals("Intro", ignoreCase = true) -> StudioColors.PlayGreen
                            m.name.equals("Groove", ignoreCase = true) -> StudioColors.Accent
                            else -> Color(m.colorHex)
                        }
                        Box(
                            modifier = Modifier
                                .offset(x = (m.beat * pixelsPerBeat + 2f).dp, y = 15.dp)
                                .clip(RoundedCornerShape(4.dp))
                                .background(badgeColor)
                                .padding(horizontal = 6.dp, vertical = 1.5.dp)
                        ) {
                            Text(
                                text = m.name,
                                color = Color(0xFF101124),
                                fontSize = 8.5.sp,
                                fontWeight = FontWeight.ExtraBold
                            )
                        }
                    }
                    // Mint playhead shield handle in ruler
                    Canvas(
                        modifier = Modifier
                            .offset(x = (playheadBeat * pixelsPerBeat - 6f).dp)
                            .width(12.dp)
                            .height(RULER_HEIGHT)
                    ) {
                        val cx = size.width / 2f
                        val shield = Path().apply {
                            moveTo(cx - 5.dp.toPx(), 0f)
                            lineTo(cx + 5.dp.toPx(), 0f)
                            lineTo(cx + 5.dp.toPx(), 8.dp.toPx())
                            lineTo(cx, 13.dp.toPx())
                            lineTo(cx - 5.dp.toPx(), 8.dp.toPx())
                            close()
                        }
                        drawPath(shield, color = StudioColors.Accent)
                        drawLine(
                            color = Color.White,
                            start = Offset(cx, 12.dp.toPx()),
                            end = Offset(cx, size.height),
                            strokeWidth = 2f
                        )
                    }
                }
            }
        }

        // Tracks Area
        Row(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(vScroll)
        ) {
            // Left Track Headers
            Column(modifier = Modifier.width(TRACK_HEADER_WIDTH)) {
                session.tracks.forEach { track ->
                    val isSelected = track.id == selectedTrackId
                    val peak = trackPeaks[track.id] ?: 0f
                    TrackHeaderCard(
                        track = track,
                        isSelected = isSelected,
                        peak = peak,
                        onSelect = { onSelectTrack(track.id) },
                        onToggleMute = { onToggleMute(track.id) },
                        onToggleSolo = { onToggleSolo(track.id) },
                        onToggleRec = { onToggleRec(track.id) },
                        onChangeVolume = { onChangeVolume(track.id, it) },
                        onDelete = { onDeleteTrack(track.id) }
                    )
                }
            }

            // Right Timeline Grid + Clips + Playhead Beam
            Box(
                modifier = Modifier
                    .weight(1f)
                    .testTag("timeline")
                    .pointerInput(hScroll) {
                        awaitEachGesture {
                            awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                            var pinching = false
                            var scale = currentScale
                            do {
                                val event = awaitPointerEvent(PointerEventPass.Initial)
                                if (event.changes.count { it.pressed } >= 2) {
                                    pinching = true
                                    val factor = event.calculateZoom()
                                    val next = (scale * factor).coerceIn(28f, 128f)
                                    val center = event.calculateCentroid(useCurrent = false)
                                    if (center != Offset.Unspecified && next != scale) {
                                        zoom(next / scale)
                                        hScroll.dispatchRawDelta((hScroll.value + center.x) * (next / scale - 1f))
                                        scale = next
                                    }
                                }
                                if (pinching) event.changes.forEach { it.consume() }
                            } while (event.changes.any { it.pressed })
                        }
                    }
                    .horizontalScroll(hScroll)
            ) {
                Box(modifier = Modifier.width(timelineWidthDp)) {
                    Column {
                        session.tracks.forEach { track ->
                            val isSelected = track.id == selectedTrackId
                            Box(
                                modifier = Modifier
                                    .width(timelineWidthDp)
                                    .height(TRACK_ROW_HEIGHT)
                                    .background(
                                        if (isSelected) StudioColors.BgPanel else StudioColors.BgCanvas
                                    )
                                    .border(0.5.dp, StudioColors.Border.copy(alpha = 0.65f))
                                    .pointerInput(track.id, editTool, pixelsPerBeat) {
                                        detectTapGestures { offset ->
                                            val beat = offset.x / (pixelsPerBeat * density)
                                            onSelectTrack(track.id)
                                            if (editTool == EditTool.DRAW) {
                                                onAddClipAt(track.id, beat)
                                            } else {
                                                onSeekBeat(beat)
                                            }
                                        }
                                    }
                            ) {
                                // Subtle cyber grid lines
                                Canvas(modifier = Modifier.fillMaxSize()) {
                                    val ppbPx = pixelsPerBeat * density
                                    for (b in 0..totalBeats.toInt()) {
                                        val x = b * ppbPx
                                        val isBar = b % session.timeSigNumerator == 0
                                        drawLine(
                                            color = if (isBar) StudioColors.Border.copy(alpha = 0.75f) else StudioColors.Border.copy(alpha = 0.28f),
                                            start = Offset(x, 0f),
                                            end = Offset(x, size.height),
                                            strokeWidth = if (isBar) 1.2f else 0.8f
                                        )
                                    }
                                }

                                // Clips
                                track.clips.forEach { clip ->
                                    val isClipSel = clip.id == selectedClipId
                                    TimelineClipBlock(
                                        track = track,
                                        clip = clip,
                                        pixelsPerBeat = pixelsPerBeat,
                                        isSelected = isClipSel,
                                        onTapAtBeat = { tapBeat ->
                                            when (editTool) {
                                                EditTool.ERASE -> onDeleteClip(track.id, clip.id)
                                                EditTool.SPLIT -> onSplitClipAtBeat(track.id, clip.id, tapBeat)
                                                else -> onSelectClip(track.id, clip.id)
                                            }
                                        },
                                        onDoubleClick = { onOpenClipEditor(track, clip) }
                                    )
                                }
                            }
                        }
                    }

                    // Glowing Neon Laser Playhead Beam spanning all tracks
                    Canvas(
                        modifier = Modifier
                            .offset(x = (playheadBeat * pixelsPerBeat - 8f).dp)
                            .width(16.dp)
                            .height(TRACK_ROW_HEIGHT * session.tracks.size)
                    ) {
                        val cx = size.width / 2f
                        drawRect(
                            brush = Brush.horizontalGradient(
                                colors = listOf(
                                    Color.Transparent,
                                    StudioColors.NeonIndigo.copy(alpha = 0.40f),
                                    StudioColors.NeonCyan.copy(alpha = 0.85f),
                                    Color.White,
                                    StudioColors.NeonCyan.copy(alpha = 0.85f),
                                    StudioColors.NeonIndigo.copy(alpha = 0.40f),
                                    Color.Transparent
                                )
                            ),
                            topLeft = Offset.Zero,
                            size = size
                        )
                        drawLine(
                            color = Color.White,
                            start = Offset(cx, 0f),
                            end = Offset(cx, size.height),
                            strokeWidth = 2.2f
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun TrackHeaderCard(
    track: Track,
    isSelected: Boolean,
    peak: Float,
    onSelect: () -> Unit,
    onToggleMute: () -> Unit,
    onToggleSolo: () -> Unit,
    onToggleRec: () -> Unit,
    onChangeVolume: (Float) -> Unit,
    onDelete: () -> Unit
) {
    val accent = Color(track.colorHex)
    Row(
        modifier = Modifier
            .width(TRACK_HEADER_WIDTH)
            .height(TRACK_ROW_HEIGHT)
            .background(
                if (isSelected) {
                    Brush.horizontalGradient(listOf(accent.copy(alpha = 0.16f), StudioColors.BgSurface))
                } else {
                    Brush.horizontalGradient(listOf(StudioColors.BgPanel, StudioColors.BgPanel))
                }
            )
            .border(0.5.dp, if (isSelected) accent.copy(alpha = 0.65f) else StudioColors.Border)
            .clickable(onClick = onSelect)
    ) {
        // Left neon accent stripe
        Box(
            modifier = Modifier
                .width(4.dp)
                .fillMaxHeight()
                .background(accent)
        )

        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight()
                .padding(horizontal = 9.dp, vertical = 7.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            // Row 1: Icon + Track Name + Delete
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = when (track.type) {
                            TrackType.DRUM -> Icons.Default.GraphicEq
                            TrackType.INSTRUMENT -> Icons.Default.Piano
                            TrackType.AUDIO -> Icons.Default.MusicNote
                        },
                        contentDescription = null,
                        tint = accent,
                        modifier = Modifier.size(14.dp)
                    )
                    Text(
                        text = track.name,
                        color = Color.White,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Icon(
                    imageVector = Icons.Default.Delete,
                    contentDescription = "Delete Track",
                    tint = StudioColors.TextMuted.copy(alpha = 0.55f),
                    modifier = Modifier
                        .size(14.dp)
                        .clickable(onClick = onDelete)
                )
            }

            // Row 2: M / S / R pills + dB readout
            Row(
                horizontalArrangement = Arrangement.spacedBy(5.dp),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                TrackTogglePill("M", track.muted, StudioColors.MuteBlue, onToggleMute)
                TrackTogglePill("S", track.solo, StudioColors.SoloAmber, onToggleSolo)
                if (track.type == TrackType.AUDIO) {
                    TrackTogglePill("R", track.recordEnabled, StudioColors.RecordRed, onToggleRec)
                }
                Spacer(Modifier.weight(1f))
                Text(
                    text = if (track.volumeDb <= -47.5f) "-∞ dB" else "%+.0f dB".format(track.volumeDb),
                    color = StudioColors.TextSecondary,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 9.5.sp
                )
            }

            // Row 3: Thick Neon Capsule Volume Bar + Mini Spectrum Meter + LED Dot
            Row(
                modifier = Modifier.fillMaxWidth().height(16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                NeonVolumeBar(
                    volumeDb = track.volumeDb,
                    accent = accent,
                    onChangeVolume = onChangeVolume,
                    modifier = Modifier.weight(1.35f).fillMaxHeight()
                )
                MiniSpectrumMeter(
                    level = peak,
                    accent = accent,
                    modifier = Modifier.weight(0.95f).fillMaxHeight()
                )
                Box(
                    modifier = Modifier
                        .size(5.dp)
                        .clip(CircleShape)
                        .background(if (track.muted) StudioColors.TextMuted else accent)
                )
            }
        }
    }
}

@Composable
private fun NeonVolumeBar(
    volumeDb: Float,
    accent: Color,
    onChangeVolume: (Float) -> Unit,
    modifier: Modifier = Modifier
) {
    val norm = ((volumeDb + 48f) / 54f).coerceIn(0f, 1f)
    val latestOnChange by rememberUpdatedState(onChangeVolume)
    Box(
        modifier = modifier
            .pointerInput(Unit) {
                detectTapGestures { pos ->
                    if (size.width > 0) {
                        val frac = (pos.x / size.width.toFloat()).coerceIn(0f, 1f)
                        latestOnChange(-48f + frac * 54f)
                    }
                }
            }
            .pointerInput(Unit) {
                detectHorizontalDragGestures { change, _ ->
                    change.consume()
                    if (size.width > 0) {
                        val frac = (change.position.x / size.width.toFloat()).coerceIn(0f, 1f)
                        latestOnChange(-48f + frac * 54f)
                    }
                }
            }
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val trackH = size.height * 0.72f
            val top = (size.height - trackH) / 2f
            val radius = CornerRadius(trackH / 2f, trackH / 2f)

            // Dark background slot
            drawRoundRect(
                color = StudioColors.BgCanvas,
                topLeft = Offset(0f, top),
                size = Size(size.width, trackH),
                cornerRadius = radius
            )

            val fillW = (size.width * norm).coerceAtLeast(trackH)
            drawRoundRect(
                brush = Brush.horizontalGradient(listOf(accent.copy(alpha = 0.85f), accent)),
                topLeft = Offset(0f, top),
                size = Size(fillW.coerceAtMost(size.width), trackH),
                cornerRadius = radius
            )

            // Crisp vertical slider cap
            val capX = (size.width * norm).coerceIn(3f, size.width - 3f)
            drawRoundRect(
                color = Color.White.copy(alpha = 0.92f),
                topLeft = Offset(capX - 2f, 1f),
                size = Size(4f, size.height - 2f),
                cornerRadius = CornerRadius(2f, 2f)
            )
        }
    }
}

@Composable
private fun MiniSpectrumMeter(
    level: Float,
    accent: Color,
    modifier: Modifier = Modifier
) {
    val clamped = level.coerceIn(0f, 1f)
    Canvas(modifier = modifier) {
        val barCount = 12
        val gap = 2f
        val barW = ((size.width - gap * (barCount - 1)) / barCount).coerceAtLeast(1.5f)
        for (i in 0 until barCount) {
            val x = i * (barW + gap)
            val threshold = (i + 1).toFloat() / barCount
            val active = clamped >= threshold * 0.85f
            val idleH = size.height * (0.25f + 0.15f * sin(i * 0.9f).coerceAtLeast(0f))
            val activeH = size.height * (0.45f + 0.55f * ((1f - abs(i - 3.5f) / 8f).coerceIn(0.2f, 1f)))
            val h = if (active) activeH else idleH
            val y = size.height - h
            drawRoundRect(
                color = if (active) accent else StudioColors.BgControl,
                topLeft = Offset(x, y),
                size = Size(barW, h),
                cornerRadius = CornerRadius(1.5f, 1.5f)
            )
        }
    }
}

@Composable
private fun TimelineClipBlock(
    track: Track,
    clip: Clip,
    pixelsPerBeat: Float,
    isSelected: Boolean,
    onTapAtBeat: (Float) -> Unit,
    onDoubleClick: () -> Unit
) {
    val color = Color(clip.colorHex)
    val latestOnTap by rememberUpdatedState(onTapAtBeat)
    val latestOnDoubleClick by rememberUpdatedState(onDoubleClick)
    val latestClipStart by rememberUpdatedState(clip.startBeat)
    val latestPpb by rememberUpdatedState(pixelsPerBeat)
    Box(
        modifier = Modifier
            .offset(x = (clip.startBeat * pixelsPerBeat).dp, y = 4.dp)
            .width((clip.lengthBeats * pixelsPerBeat).dp.coerceAtLeast(2.dp))
            .height(TRACK_ROW_HEIGHT - 8.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(color.copy(alpha = if (clip.muted) 0.06f else 0.18f))
            .border(
                width = if (isSelected) 2.dp else 1.dp,
                color = if (isSelected) StudioColors.Teal else color.copy(alpha = 0.44f),
                shape = RoundedCornerShape(12.dp)
            )
            .pointerInput(clip.id) {
                detectTapGestures(
                    onTap = { pos ->
                        val tapBeat = latestClipStart + (pos.x / (latestPpb * density))
                        latestOnTap(tapBeat)
                    },
                    onDoubleTap = { latestOnDoubleClick() }
                )
            }
    ) {
        // Translucent Header Band
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(18.dp)
                .background(
                    Brush.horizontalGradient(
                        listOf(color.copy(alpha = 0.42f), color.copy(alpha = 0.18f))
                    )
                )
                .padding(horizontal = 7.dp),
            contentAlignment = Alignment.CenterStart
        ) {
            Text(
                text = clip.name,
                color = Color.White,
                fontSize = 9.5.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        // Layered Waveform Preview
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .padding(top = 19.dp, bottom = 4.dp, start = 4.dp, end = 4.dp)
        ) {
            val midY = size.height / 2f
            drawLine(
                color = color.copy(alpha = 0.35f),
                start = Offset(0f, midY),
                end = Offset(size.width, midY),
                strokeWidth = 1f
            )

            val peaks = buildVisualWaveform(track, clip, buckets = 96)
            if (peaks.isEmpty()) return@Canvas

            val stepX = size.width / peaks.size.toFloat()
            val isSmoothPad = track.type == TrackType.INSTRUMENT &&
                (track.synthPreset == SynthPreset.WARM_PAD || track.synthPreset == SynthPreset.LUSH_STRINGS)

            if (isSmoothPad) {
                val outerPath = Path().apply {
                    moveTo(0f, midY)
                    peaks.forEachIndexed { i, p ->
                        lineTo(i * stepX, midY - p * midY * 0.92f)
                    }
                    lineTo(size.width, midY)
                    for (i in peaks.indices.reversed()) {
                        lineTo(i * stepX, midY + peaks[i] * midY * 0.92f)
                    }
                    close()
                }
                val innerPath = Path().apply {
                    moveTo(0f, midY)
                    peaks.forEachIndexed { i, p ->
                        lineTo(i * stepX, midY - p * midY * 0.52f)
                    }
                    lineTo(size.width, midY)
                    for (i in peaks.indices.reversed()) {
                        lineTo(i * stepX, midY + peaks[i] * midY * 0.52f)
                    }
                    close()
                }
                drawPath(outerPath, color = color.copy(alpha = 0.32f))
                drawPath(innerPath, color = color.copy(alpha = 0.78f))
            } else {
                val strokeW = maxOf(1.6f, stepX * 0.62f)
                peaks.forEachIndexed { i, p ->
                    val x = i * stepX + stepX * 0.5f
                    val amp = (p * midY * 0.92f).coerceAtLeast(1.2f)
                    drawLine(
                        color = color.copy(alpha = 0.35f),
                        start = Offset(x, midY - amp),
                        end = Offset(x, midY + amp),
                        strokeWidth = strokeW * 1.45f
                    )
                    drawLine(
                        color = color.copy(alpha = 0.96f),
                        start = Offset(x, midY - amp * 0.85f),
                        end = Offset(x, midY + amp * 0.85f),
                        strokeWidth = strokeW * 0.78f
                    )
                }
            }
            for (lane in listOf(clip.levelCurve, clip.panCurve)) {
                lane.zipWithNext { a, b ->
                    drawLine(
                        if (lane === clip.levelCurve) StudioColors.Teal else StudioColors.NeonViolet,
                        Offset(a.x * size.width, (1f - a.y) * size.height),
                        Offset(b.x * size.width, (1f - b.y) * size.height),
                        2.dp.toPx()
                    )
                }
            }
        }
    }
}

/**
 * Produces real peaks for audio clips or faithful rhythmic/melodic waveform envelopes
 * for drum and MIDI clips so every timeline clip displays vivid studio waveforms.
 */
private fun buildVisualWaveform(track: Track, clip: Clip, buckets: Int): List<Float> {
    if (track.type == TrackType.AUDIO) {
        return clip.waveformPeaks
    }
    val out = FloatArray(buckets)
    when (track.type) {
        TrackType.DRUM -> {
            val pat = clip.drumPattern ?: return emptyList()
            for (i in 0 until buckets) {
                val frac = i.toFloat() / buckets
                val totalSteps = (clip.lengthBeats * 4f).coerceAtLeast(16f)
                val stepF = frac * totalSteps
                val step = stepF.toInt() % 16
                val sub = stepF - stepF.toInt()
                var energy = 0.04f
                for (r in 0..7) {
                    if (pat.isActive(r, step)) {
                        val weight = when (r) {
                            0 -> 0.96f // Kick
                            1, 2 -> 0.82f // Snare / Clap
                            5, 6 -> 0.70f // Toms
                            7 -> 0.65f // Crash
                            else -> 0.42f // Hats
                        }
                        val decay = if (r == 7 || r == 4) 2.2f else 5.5f
                        val env = exp(-sub * decay)
                        val ripple = 0.65f + 0.35f * abs(sin(i * 1.7f + r))
                        energy = maxOf(energy, weight * env * ripple)
                    }
                }
                out[i] = energy.coerceIn(0.03f, 1f)
            }
        }
        TrackType.INSTRUMENT -> {
            if (clip.notes.isEmpty()) return emptyList()
            val len = clip.lengthBeats.coerceAtLeast(1f)
            val isPad = track.synthPreset == SynthPreset.WARM_PAD || track.synthPreset == SynthPreset.LUSH_STRINGS
            for (i in 0 until buckets) {
                val beat = (i.toFloat() / buckets) * len
                var amp = 0.03f
                for (n in clip.notes) {
                    if (beat >= n.startBeat && beat <= n.startBeat + n.durationBeats) {
                        val rel = ((beat - n.startBeat) / n.durationBeats.coerceAtLeast(0.1f)).coerceIn(0f, 1f)
                        val vel = (n.velocity / 127f).coerceIn(0.3f, 1f)
                        val shape = if (isPad) {
                            sin(rel * PI).toFloat() * 0.85f + 0.15f
                        } else {
                            exp(-rel * 3.2f) * (0.65f + 0.35f * abs(sin(i * 2.1f + n.pitch)))
                        }
                        amp = maxOf(amp, vel * shape)
                    }
                }
                out[i] = amp.coerceIn(0.03f, 1f)
            }
        }
        TrackType.AUDIO -> Unit
    }
    return out.toList()
}

@Composable
private fun TrackTogglePill(label: String, active: Boolean, activeColor: Color, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .size(width = 24.dp, height = 20.dp)
            .clip(RoundedCornerShape(5.dp))
            .background(if (active) activeColor.copy(alpha = 0.9f) else StudioColors.BgControl)
            .border(1.dp, if (active) activeColor else StudioColors.Border, RoundedCornerShape(5.dp))
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            color = if (active) Color(0xFF101124) else StudioColors.TextSecondary,
            fontSize = 9.5.sp,
            fontWeight = FontWeight.Bold
        )
    }
}

@Composable
private fun NeonToolbarChip(
    label: String,
    selected: Boolean,
    borderBrush: Brush,
    selectedBg: Color,
    selectedText: Color,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(6.dp))
            .background(if (selected) selectedBg else StudioColors.BgControl)
            .then(
                if (selected) {
                    Modifier.border(1.2.dp, borderBrush, RoundedCornerShape(6.dp))
                } else {
                    Modifier.border(1.dp, StudioColors.Border, RoundedCornerShape(6.dp))
                }
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 5.dp)
    ) {
        Text(
            text = label,
            color = if (selected) selectedText else StudioColors.TextSecondary,
            fontSize = 10.5.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
        )
    }
}

@Composable
private fun GlassIconAction(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(6.dp))
            .background(StudioColors.BgControl)
            .border(1.dp, StudioColors.Border, RoundedCornerShape(6.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Icon(icon, contentDescription = label, tint = StudioColors.TextSecondary, modifier = Modifier.size(13.dp))
        Text(label, color = StudioColors.TextSecondary, fontSize = 10.sp)
    }
}
