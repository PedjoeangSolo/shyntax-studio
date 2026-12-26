package studio.shyntax.soundcraft.ui.components

import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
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
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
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
import studio.shyntax.soundcraft.model.Track
import studio.shyntax.soundcraft.model.TrackType
import studio.shyntax.soundcraft.model.WorkspaceTab
import studio.shyntax.soundcraft.ui.theme.StudioColors

private val TRACK_HEADER_WIDTH = 196.dp
private val TRACK_ROW_HEIGHT = 76.dp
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
    onDuplicateClip: () -> Unit,
    onAddMarker: () -> Unit,
    onAddTrack: () -> Unit,
    onImportWav: () -> Unit,
    onSelectMode: (EditMode) -> Unit,
    onSelectTool: (EditTool) -> Unit,
    onZoom: (Float) -> Unit
) {
    val hScroll = rememberScrollState()
    val vScroll = rememberScrollState()
    val totalBeats = maxOf(session.lengthBeats, 24f)
    val timelineWidthDp = (totalBeats * pixelsPerBeat).dp

    Column(modifier = Modifier.fillMaxSize().background(StudioColors.BgCanvas)) {
        // Edit toolbar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(38.dp)
                .background(StudioColors.BgSurface)
                .border(1.dp, StudioColors.Border)
                .padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            // Modes (Grid / Slip / Shuffle)
            EditMode.entries.forEach { mode ->
                val sel = mode == editMode
                SmallToolbarChip(
                    label = mode.label,
                    selected = sel,
                    accent = StudioColors.Teal,
                    onClick = { onSelectMode(mode) }
                )
            }
            Box(Modifier.width(1.dp).height(20.dp).background(StudioColors.Border))
            // Tools
            EditTool.entries.forEach { tool ->
                val sel = tool == editTool
                SmallToolbarChip(
                    label = tool.label,
                    selected = sel,
                    accent = StudioColors.SoloAmber,
                    onClick = { onSelectTool(tool) }
                )
            }
            Box(Modifier.width(1.dp).height(20.dp).background(StudioColors.Border))
            SmallIconAction(Icons.Default.ContentCut, "Split", onSplitAtPlayhead)
            SmallIconAction(Icons.Default.ContentCopy, "Dup", onDuplicateClip)
            SmallIconAction(Icons.Default.BookmarkAdd, "Mark", onAddMarker)
            Spacer(Modifier.weight(1f))
            SmallIconAction(Icons.Default.UploadFile, "Import WAV", onImportWav)
            SmallIconAction(Icons.Default.ZoomOut, "Zoom Out") { onZoom(0.8f) }
            SmallIconAction(Icons.Default.ZoomIn, "Zoom In") { onZoom(1.25f) }
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .background(StudioColors.Teal)
                    .clickable(onClick = onAddTrack)
                    .padding(horizontal = 9.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                Icon(Icons.Default.Add, contentDescription = "New Track", tint = Color(0xFF062621), modifier = Modifier.size(14.dp))
                Text("Track", color = Color(0xFF062621), fontSize = 10.sp, fontWeight = FontWeight.Bold)
            }
        }

        // Ruler Row
        Row(modifier = Modifier.fillMaxWidth().height(RULER_HEIGHT)) {
            Box(
                modifier = Modifier
                    .width(TRACK_HEADER_WIDTH)
                    .fillMaxHeight()
                    .background(StudioColors.BgPanel)
                    .border(1.dp, StudioColors.Border)
                    .padding(horizontal = 10.dp),
                contentAlignment = Alignment.CenterStart
            ) {
                Text(
                    text = "TRACKS (${session.tracks.size})",
                    color = StudioColors.TextMuted,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 0.8.sp
                )
            }

            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .horizontalScroll(hScroll)
                    .background(Color(0xFF15181E))
                    .border(1.dp, StudioColors.Border)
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
                    // Loop region highlight
                    if (session.loopEnabled && session.loopEndBeat > session.loopStartBeat) {
                        Box(
                            modifier = Modifier
                                .offset(x = (session.loopStartBeat * pixelsPerBeat).dp)
                                .width(((session.loopEndBeat - session.loopStartBeat) * pixelsPerBeat).dp)
                                .height(6.dp)
                                .background(StudioColors.Teal.copy(alpha = 0.75f))
                        )
                    }
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val ppbPx = pixelsPerBeat * density
                        val total = totalBeats.toInt()
                        for (b in 0..total) {
                            val x = b * ppbPx
                            val isBar = b % session.timeSigNumerator == 0
                            drawLine(
                                color = if (isBar) StudioColors.BorderLight else StudioColors.Border,
                                start = Offset(x, if (isBar) 8f else size.height * 0.55f),
                                end = Offset(x, size.height),
                                strokeWidth = if (isBar) 2f else 1f
                            )
                        }
                    }
                    val totalBars = (totalBeats / session.timeSigNumerator).toInt()
                    for (bar in 0..totalBars) {
                        val xDp = (bar * session.timeSigNumerator * pixelsPerBeat + 4f).dp
                        Text(
                            text = "${bar + 1}",
                            color = StudioColors.TextSecondary,
                            fontFamily = FontFamily.Monospace,
                            fontSize = 10.sp,
                            modifier = Modifier.offset(x = xDp, y = 8.dp)
                        )
                    }
                    // Markers
                    session.markers.forEach { m ->
                        Box(
                            modifier = Modifier
                                .offset(x = (m.beat * pixelsPerBeat).dp, y = 18.dp)
                                .clip(RoundedCornerShape(3.dp))
                                .background(Color(m.colorHex).copy(alpha = 0.85f))
                                .padding(horizontal = 4.dp, vertical = 1.dp)
                        ) {
                            Text(m.name, color = Color(0xFF0A0C10), fontSize = 8.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                    // Playhead handle
                    Box(
                        modifier = Modifier
                            .offset(x = (playheadBeat * pixelsPerBeat - 4f).dp)
                            .width(8.dp)
                            .height(RULER_HEIGHT)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .clip(RoundedCornerShape(2.dp))
                                .background(StudioColors.Teal)
                        )
                    }
                }
            }
        }

        // Tracks area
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

            // Right Timeline Grid + Clips
            Box(
                modifier = Modifier
                    .weight(1f)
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
                                        if (isSelected) Color(0xFF19202A) else StudioColors.BgCanvas
                                    )
                                    .border(0.5.dp, StudioColors.Border.copy(alpha = 0.7f))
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
                                // Grid lines
                                Canvas(modifier = Modifier.fillMaxSize()) {
                                    val ppbPx = pixelsPerBeat * density
                                    for (b in 0..totalBeats.toInt()) {
                                        val x = b * ppbPx
                                        val isBar = b % session.timeSigNumerator == 0
                                        drawLine(
                                            color = if (isBar) StudioColors.Border else StudioColors.Border.copy(alpha = 0.35f),
                                            start = Offset(x, 0f),
                                            end = Offset(x, size.height),
                                            strokeWidth = if (isBar) 1.5f else 1f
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
                                        onClick = {
                                            when (editTool) {
                                                EditTool.ERASE -> onDeleteClip(track.id, clip.id)
                                                EditTool.SPLIT -> {
                                                    onSelectClip(track.id, clip.id)
                                                    onSplitAtPlayhead()
                                                }
                                                else -> onSelectClip(track.id, clip.id)
                                            }
                                        },
                                        onDoubleClick = { onOpenClipEditor(track, clip) }
                                    )
                                }
                            }
                        }
                    }

                    // Playhead line spanning all tracks
                    Box(
                        modifier = Modifier
                            .offset(x = (playheadBeat * pixelsPerBeat).dp)
                            .width(2.dp)
                            .height(TRACK_ROW_HEIGHT * session.tracks.size)
                            .background(StudioColors.Teal)
                    )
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
            .background(if (isSelected) StudioColors.BgElevated else StudioColors.BgPanel)
            .border(0.5.dp, if (isSelected) accent.copy(alpha = 0.7f) else StudioColors.Border)
            .clickable(onClick = onSelect)
    ) {
        // Color stripe
        Box(
            modifier = Modifier
                .width(5.dp)
                .fillMaxHeight()
                .background(accent)
        )
        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight()
                .padding(horizontal = 7.dp, vertical = 5.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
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
                        modifier = Modifier.size(13.dp)
                    )
                    Text(
                        text = track.name,
                        color = StudioColors.TextPrimary,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Icon(
                    imageVector = Icons.Default.Delete,
                    contentDescription = "Delete Track",
                    tint = StudioColors.TextMuted.copy(alpha = 0.6f),
                    modifier = Modifier
                        .size(14.dp)
                        .clickable(onClick = onDelete)
                )
            }

            // M / S / R buttons
            Row(
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                TrackTogglePill("M", track.muted, StudioColors.MuteBlue, onToggleMute)
                TrackTogglePill("S", track.solo, StudioColors.SoloAmber, onToggleSolo)
                if (track.type == TrackType.AUDIO) {
                    TrackTogglePill("R", track.recordEnabled, StudioColors.RecordRed, onToggleRec)
                }
                Spacer(Modifier.weight(1f))
                Text(
                    text = if (track.volumeDb <= -59f) "-∞" else "%+.0fdB".format(track.volumeDb),
                    color = StudioColors.TextMuted,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 9.sp
                )
            }

            // Compact Volume Slider
            Slider(
                value = track.volumeDb,
                onValueChange = onChangeVolume,
                valueRange = -48f..6f,
                colors = SliderDefaults.colors(
                    thumbColor = accent,
                    activeTrackColor = accent,
                    inactiveTrackColor = StudioColors.BgCanvas
                ),
                modifier = Modifier.height(18.dp)
            )
        }
        // Mini peak meter on header right edge
        Box(
            modifier = Modifier
                .width(5.dp)
                .fillMaxHeight()
                .background(Color(0xFF0E1014))
        ) {
            val h = peak.coerceIn(0f, 1f)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .fillMaxHeight(h)
                    .align(Alignment.BottomCenter)
                    .background(
                        when {
                            h > 0.9f -> StudioColors.MeterRed
                            h > 0.7f -> StudioColors.MeterYellow
                            else -> StudioColors.MeterGreen
                        }
                    )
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
    onClick: () -> Unit,
    onDoubleClick: () -> Unit
) {
    val color = Color(clip.colorHex)
    Box(
        modifier = Modifier
            .offset(x = (clip.startBeat * pixelsPerBeat).dp, y = 4.dp)
            .width((clip.lengthBeats * pixelsPerBeat).dp.coerceAtLeast(24.dp))
            .height(TRACK_ROW_HEIGHT - 8.dp)
            .clip(RoundedCornerShape(6.dp))
            .background(color.copy(alpha = if (clip.muted) 0.14f else 0.28f))
            .border(
                width = if (isSelected) 2.dp else 1.dp,
                color = if (isSelected) Color.White else color.copy(alpha = 0.85f),
                shape = RoundedCornerShape(6.dp)
            )
            .pointerInput(clip.id) {
                detectTapGestures(
                    onTap = { onClick() },
                    onDoubleTap = { onDoubleClick() }
                )
            }
    ) {
        // Header strip
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(16.dp)
                .background(color.copy(alpha = 0.85f))
                .padding(horizontal = 5.dp),
            contentAlignment = Alignment.CenterStart
        ) {
            Text(
                text = clip.name,
                color = Color(0xFF0A0C10),
                fontSize = 9.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        // Content preview (waveform / MIDI notes / drum hits)
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .padding(top = 18.dp, bottom = 3.dp, start = 3.dp, end = 3.dp)
        ) {
            when (track.type) {
                TrackType.AUDIO -> {
                    val peaks = clip.waveformPeaks
                    if (peaks.isNotEmpty()) {
                        val w = size.width / peaks.size
                        val mid = size.height / 2f
                        peaks.forEachIndexed { idx, p ->
                            val hh = (p * mid).coerceAtLeast(1.5f)
                            drawLine(
                                color = color.copy(alpha = 0.95f),
                                start = Offset(idx * w, mid - hh),
                                end = Offset(idx * w, mid + hh),
                                strokeWidth = maxOf(1.5f, w * 0.7f)
                            )
                        }
                    }
                }
                TrackType.INSTRUMENT -> {
                    if (clip.notes.isNotEmpty()) {
                        val minP = clip.notes.minOf { it.pitch } - 2
                        val maxP = (clip.notes.maxOf { it.pitch } + 2).coerceAtLeast(minP + 8)
                        val span = (maxP - minP).toFloat()
                        clip.notes.forEach { n ->
                            val x1 = (n.startBeat / clip.lengthBeats) * size.width
                            val x2 = ((n.startBeat + n.durationBeats) / clip.lengthBeats) * size.width
                            val y = size.height - ((n.pitch - minP) / span) * size.height
                            drawLine(
                                color = Color.White.copy(alpha = 0.88f),
                                start = Offset(x1.coerceIn(0f, size.width), y.coerceIn(0f, size.height)),
                                end = Offset(x2.coerceIn(0f, size.width), y.coerceIn(0f, size.height)),
                                strokeWidth = 4f
                            )
                        }
                    }
                }
                TrackType.DRUM -> {
                    val pat = clip.drumPattern ?: return@Canvas
                    val stepW = size.width / 16f
                    val rowH = size.height / 8f
                    for (r in 0..7) {
                        for (s in 0..15) {
                            if (pat.isActive(r, s)) {
                                drawRect(
                                    color = Color.White.copy(alpha = 0.82f),
                                    topLeft = Offset(s * stepW + 1f, r * rowH + 1f),
                                    size = androidx.compose.ui.geometry.Size(
                                        maxOf(2f, stepW - 2f),
                                        maxOf(2f, rowH - 2f)
                                    )
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TrackTogglePill(label: String, active: Boolean, activeColor: Color, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .size(width = 22.dp, height = 18.dp)
            .clip(RoundedCornerShape(4.dp))
            .background(if (active) activeColor else StudioColors.BgControl)
            .border(1.dp, if (active) activeColor else StudioColors.Border, RoundedCornerShape(4.dp))
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            color = if (active) Color(0xFF0A0C10) else StudioColors.TextSecondary,
            fontSize = 9.sp,
            fontWeight = FontWeight.Bold
        )
    }
}

@Composable
private fun SmallToolbarChip(label: String, selected: Boolean, accent: Color, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(5.dp))
            .background(if (selected) accent.copy(alpha = 0.22f) else StudioColors.BgControl)
            .border(1.dp, if (selected) accent else StudioColors.Border, RoundedCornerShape(5.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 4.dp)
    ) {
        Text(
            text = label,
            color = if (selected) accent else StudioColors.TextSecondary,
            fontSize = 10.sp,
            fontWeight = FontWeight.SemiBold
        )
    }
}

@Composable
private fun SmallIconAction(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(5.dp))
            .background(StudioColors.BgControl)
            .clickable(onClick = onClick)
            .padding(horizontal = 7.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        Icon(icon, contentDescription = label, tint = StudioColors.TextSecondary, modifier = Modifier.size(13.dp))
        Text(label, color = StudioColors.TextSecondary, fontSize = 9.sp)
    }
}
