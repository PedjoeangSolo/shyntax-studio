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
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.BookmarkAdd
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.ContentCut
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Piano
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material.icons.filled.ZoomIn
import androidx.compose.material.icons.filled.ZoomOut
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.material.icons.filled.Build
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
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
import studio.shyntax.soundcraft.model.Track
import studio.shyntax.soundcraft.model.TrackType
import studio.shyntax.soundcraft.ui.theme.StudioColors

private val TRACK_HEADER_WIDTH = 126.dp
private val TRACK_ROW_HEIGHT = 54.dp
private val RULER_HEIGHT = 32.dp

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
    onLoopRange: (Float, Float) -> Unit,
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
    var selection by remember(pixelsPerBeat, session.id) { mutableStateOf<Pair<Float, Float>?>(null) }
    val totalBeats = maxOf(session.lengthBeats, 24f)
    val timelineWidthDp = (totalBeats * pixelsPerBeat).dp

    Column(modifier = Modifier.fillMaxSize().background(StudioColors.BgCanvas)) {
        var toolsOpen by remember { mutableStateOf(false) }
        val showTools = toolsOpen || editTool != EditTool.SMART
        if (showTools) Row(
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
            // Edit modes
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

        }

        Row(modifier = Modifier.fillMaxWidth().height(RULER_HEIGHT)) {
            Row(Modifier.width(TRACK_HEADER_WIDTH).fillMaxHeight().background(StudioColors.BgSurface),
                verticalAlignment = Alignment.CenterVertically) {
                Row(Modifier.weight(1f).fillMaxHeight().clickable {
                    if (editTool != EditTool.SMART) onSelectTool(EditTool.SMART)
                    toolsOpen = !showTools
                }, verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center) {
                    val tint = if (showTools) StudioColors.Accent else StudioColors.TextPrimary
                    Icon(Icons.Default.Build, null, Modifier.size(14.dp), tint)
                    Spacer(Modifier.width(6.dp))
                    Text("Tools", fontSize = 12.sp, color = tint)
                }
                Box(Modifier.width(40.dp).fillMaxHeight().background(StudioColors.BgElevated)
                    .clickable(onClick = onAddTrack), contentAlignment = Alignment.Center) {
                    Icon(Icons.Default.Add, "New Track", tint = StudioColors.Accent)
                }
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
                        .pointerInput(pixelsPerBeat, editMode, totalBeats) {
                            var anchor = 0f
                            fun toBeat(x: Float): Float {
                                val beat = (x / (pixelsPerBeat * density)).coerceIn(0f, totalBeats)
                                return if (editMode == EditMode.GRID) kotlin.math.round(beat * 2f) / 2f else beat
                            }
                            detectDragGesturesAfterLongPress(
                                onDragStart = { anchor = toBeat(it.x) },
                                onDragCancel = { selection = null },
                                onDragEnd = {
                                    selection?.let { (start, end) ->
                                        if (end - start >= 0.25f) onLoopRange(start, end)
                                    }
                                    selection = null
                                },
                                onDrag = { change, _ ->
                                    val beat = toBeat(change.position.x)
                                    selection = minOf(anchor, beat) to maxOf(anchor, beat)
                                    change.consume()
                                }
                            )
                        }
                ) {
                    val start = selection?.first ?: session.loopStartBeat
                    val end = selection?.second ?: session.loopEndBeat
                    if ((session.loopEnabled || selection != null) && end > start) {
                        Box(Modifier.offset(x = (start * pixelsPerBeat).dp)
                            .width(((end - start) * pixelsPerBeat).dp)
                            .fillMaxHeight().background(StudioColors.Accent.copy(alpha = 0.12f))) {
                            Box(Modifier.fillMaxWidth().height(3.dp).background(StudioColors.Accent))
                        }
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
                                .offset(x = (m.beat * pixelsPerBeat + 23f).dp, y = 8.dp)
                                .clip(RoundedCornerShape(4.dp))
                                .background(badgeColor)
                                .padding(horizontal = 6.dp, vertical = 1.5.dp)
                        ) {
                            Text(
                                text = m.name,
                                color = Color(0xFF101124),
                                fontSize = 10.sp,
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
                                // Beat grid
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
                                        onSelect = { onSelectClip(track.id, clip.id) },
                                        onDuplicate = onDuplicateClip,
                                        onLoop = { onLoopRange(clip.startBeat, clip.startBeat + clip.lengthBeats) },
                                        onDelete = { onDeleteClip(track.id, clip.id) },
                                        onDoubleClick = { onOpenClipEditor(track, clip) }
                                    )
                                }
                            }
                        }
                    }

                    Canvas(Modifier.offset(x = (playheadBeat * pixelsPerBeat - 1f).dp)
                        .width(2.dp).height(TRACK_ROW_HEIGHT * session.tracks.size)) {
                        val cx = size.width / 2f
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
    var expanded by remember(track.id) { mutableStateOf(false) }
    Row(Modifier.width(TRACK_HEADER_WIDTH).height(TRACK_ROW_HEIGHT)
        .background(if (isSelected) StudioColors.BgElevated else StudioColors.BgSurface)
        .border(0.5.dp, StudioColors.BgCanvas), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.width(36.dp).fillMaxHeight()
            .background(if (isSelected) accent else accent.copy(alpha = 0.13f))
            .clickable { onSelect(); expanded = true }, contentAlignment = Alignment.Center) {
            val icon = when (track.type) {
                TrackType.DRUM -> Icons.Default.GraphicEq
                TrackType.INSTRUMENT -> Icons.Default.Piano
                TrackType.AUDIO -> Icons.Default.MusicNote
            }
            Icon(icon, "Channel ${track.name}", Modifier.size(20.dp),
                if (isSelected) StudioColors.BgCanvas else accent)
            DropdownMenu(expanded, { expanded = false }, containerColor = StudioColors.BgPanel) {
                DropdownMenuItem(text = { Text(if (track.muted) "Unmute" else "Mute") },
                    onClick = { onToggleMute(); expanded = false })
                DropdownMenuItem(text = { Text(if (track.solo) "Solo off" else "Solo") },
                    onClick = { onToggleSolo(); expanded = false })
                if (track.type == TrackType.AUDIO) {
                    DropdownMenuItem(text = { Text(if (track.recordEnabled) "Disarm" else "Arm recording") },
                        onClick = { onToggleRec(); expanded = false })
                }
                DropdownMenuItem(text = { Text("Delete track", color = StudioColors.RecordRed) },
                    onClick = { expanded = false; onDelete() })
            }
        }
        Column(Modifier.weight(1f).fillMaxHeight().padding(horizontal = 7.dp),
            verticalArrangement = Arrangement.Center) {
            val status = when {
                track.muted -> "M  "
                track.solo -> "S  "
                track.recordEnabled -> "●  "
                else -> ""
            }
            Text(status + track.name, Modifier.fillMaxWidth().clickable(onClick = onSelect),
                color = if (track.muted) StudioColors.TextMuted else accent,
                fontSize = 11.sp, fontWeight = FontWeight.Bold, maxLines = 1,
                overflow = TextOverflow.Ellipsis)
            NeonVolumeBar(track.volumeDb, accent, onChangeVolume, Modifier.fillMaxWidth().height(24.dp))
        }
        Box(Modifier.width(3.dp).fillMaxHeight(peak.coerceIn(0f, 1f)).background(accent))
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
            val trackH = 3.dp.toPx()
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

            val capX = size.width * norm
            drawCircle(StudioColors.BgCanvas, 6.dp.toPx(), Offset(capX, size.height / 2f))
            drawCircle(accent, 4.5.dp.toPx(), Offset(capX, size.height / 2f))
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
    onSelect: () -> Unit,
    onDuplicate: () -> Unit,
    onLoop: () -> Unit,
    onDelete: () -> Unit,
    onDoubleClick: () -> Unit
) {
    val color = Color(clip.colorHex)
    val ink = Color(0xFF20252B)
    val tap by rememberUpdatedState(onTapAtBeat)
    val edit by rememberUpdatedState(onDoubleClick)
    val select by rememberUpdatedState(onSelect)
    var actions by remember(clip.id) { mutableStateOf(false) }
    val length = clip.lengthBeats.coerceAtLeast(0.001f)
    Box(Modifier.offset(x = (clip.startBeat * pixelsPerBeat).dp, y = 2.dp)
        .testTag("timeline-${clip.id}")
        .width((length * pixelsPerBeat - 1.5f).coerceAtLeast(2f).dp)
        .height(TRACK_ROW_HEIGHT - 4.dp)
        .clip(RoundedCornerShape(4.dp))
        .background(if (clip.muted || track.muted) color.copy(alpha = 0.4f) else color)
        .border(if (isSelected) 2.dp else 0.5.dp,
            if (isSelected) Color.White else ink.copy(alpha = 0.3f), RoundedCornerShape(4.dp))
        .pointerInput(clip.id, clip.startBeat, pixelsPerBeat) {
            detectTapGestures(
                onTap = { tap(clip.startBeat + it.x / (pixelsPerBeat * density)) },
                onDoubleTap = { edit() },
                onLongPress = { select(); actions = true }
            )
        }) {
        Text(clip.name, Modifier.padding(start = 6.dp, top = 2.dp, end = 6.dp),
            color = ink, fontWeight = FontWeight.Bold, fontSize = 10.sp, maxLines = 1,
            overflow = TextOverflow.Ellipsis)
        Canvas(Modifier.fillMaxSize().padding(top = 17.dp, bottom = 4.dp, start = 3.dp, end = 3.dp)) {
            if (size.width <= 0f || size.height <= 0f) return@Canvas
            val dx = size.width / length
            val noteColor = ink.copy(alpha = 0.74f)
            when (track.type) {
                TrackType.DRUM -> {
                    val pattern = clip.drumPattern ?: return@Canvas
                    val dy = size.height / 8f
                    for (step in 0 until kotlin.math.ceil(length * 4f).toInt()) {
                        for (row in 0..7) {
                            if (pattern.isActive(row, step % 16)) {
                                drawRect(noteColor, Offset(step * dx / 4f, (7 - row) * dy),
                                    Size(dx * 0.16f, dy * 0.74f))
                            }
                        }
                    }
                }
                TrackType.INSTRUMENT -> {
                    val low = clip.notes.minOfOrNull { it.pitch } ?: return@Canvas
                    val high = clip.notes.maxOf { it.pitch }
                    val dy = size.height / (high - low + 1).coerceAtLeast(8)
                    val bar = dy.coerceAtLeast(1.6.dp.toPx())
                    for (note in clip.notes) {
                        val y = (size.height - bar) / 2f + ((high + low) / 2f - note.pitch) * dy
                        drawRect(noteColor, Offset(note.startBeat * dx, y),
                            Size((note.durationBeats * dx - 1.dp.toPx()).coerceAtLeast(1f), bar))
                    }
                }
                TrackType.AUDIO -> {
                    val mid = size.height / 2f
                    val width = size.width / clip.waveformPeaks.size.coerceAtLeast(1)
                    clip.waveformPeaks.forEachIndexed { i, peak ->
                        val x = (i + 0.5f) * width
                        val amplitude = mid * peak.coerceIn(0f, 1f)
                        drawLine(noteColor, Offset(x, mid - amplitude), Offset(x, mid + amplitude), width * 0.85f)
                    }
                }
            }
            for (lane in listOf(clip.levelCurve, clip.panCurve)) {
                lane.zipWithNext { a, b ->
                    drawLine(if (lane === clip.levelCurve) Color.White else ink,
                        Offset(a.x * size.width, (1f - a.y) * size.height),
                        Offset(b.x * size.width, (1f - b.y) * size.height), 2.dp.toPx())
                }
            }
        }
        DropdownMenu(actions, { actions = false }, containerColor = StudioColors.BgPanel) {
            DropdownMenuItem(text = { Text("Edit clip") }, onClick = { actions = false; onDoubleClick() })
            DropdownMenuItem(text = { Text("Loop clip") }, onClick = { actions = false; onLoop() })
            DropdownMenuItem(text = { Text("Duplicate") }, onClick = { actions = false; onDuplicate() })
            DropdownMenuItem(text = { Text("Delete clip", color = StudioColors.RecordRed) },
                onClick = { actions = false; onDelete() })
        }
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
