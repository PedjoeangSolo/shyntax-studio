package studio.shyntax.soundcraft.ui.components

import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.Icon
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import studio.shyntax.soundcraft.model.*
import studio.shyntax.soundcraft.ui.DawViewModel
import studio.shyntax.soundcraft.ui.theme.StudioColors as Ink
import kotlin.math.abs
import kotlin.math.roundToInt

@Composable
fun StudioRail(active: WorkspaceTab, select: (WorkspaceTab) -> Unit) {
    Column(
        Modifier.width(80.dp).fillMaxHeight().background(Ink.BgPanel)
            .verticalScroll(rememberScrollState()).padding(5.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        WorkspaceTab.entries.forEach { tab ->
            val icon = when (tab) {
                WorkspaceTab.EDIT -> Icons.Rounded.ViewTimeline
                WorkspaceTab.SHAPE -> Icons.Rounded.Gesture
                WorkspaceTab.DRUMS -> Icons.Rounded.GridView
                WorkspaceTab.PIANO -> Icons.Rounded.Piano
                WorkspaceTab.MIX -> Icons.Rounded.Tune
                WorkspaceTab.LIBRARY -> Icons.Rounded.LibraryMusic
            }
            val selected = active == tab
            val color = if (selected) Ink.BgCanvas else Ink.TextSecondary
            Column(
                Modifier.fillMaxWidth().height(47.dp).clip(RoundedCornerShape(14.dp))
                    .background(if (selected) Ink.Teal else Ink.BgPanel)
                    .clickable { select(tab) },
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Icon(icon, null, Modifier.size(20.dp), tint = color)
                Text(tab.label, color = color, fontSize = 10.sp, fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
private fun Action(label: String, selected: Boolean = false, click: () -> Unit) {
    Box(Modifier.clip(RoundedCornerShape(12.dp))
        .background(if (selected) Ink.Teal else Ink.BgElevated)
        .clickable(onClick = click).padding(horizontal = 12.dp, vertical = 9.dp)) {
        Text(label, color = if (selected) Ink.BgCanvas else Ink.TextPrimary,
            fontSize = 12.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
    }
}

private enum class Tool { Volume, Pan, Slice, Stretch }

@Composable
fun ShapeEditor(vm: DawViewModel, track: Track?, clip: Clip?, busy: Boolean) {
    if (track == null || clip == null) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Action("Pilih klip di Arrange", true) { vm.selectTab(WorkspaceTab.EDIT) }
        }
        return
    }
    key(clip) {
        var tool by remember { mutableStateOf(Tool.Volume) }
        var level by remember { mutableStateOf(clip.levelCurve) }
        var pan by remember { mutableStateOf(clip.panCurve) }
        var count by remember { mutableIntStateOf(4) }
        var order by remember { mutableStateOf(emptyList<Int>()) }
        var ratio by remember { mutableFloatStateOf(1f) }
        val slicing = tool == Tool.Slice
        val stretching = tool == Tool.Stretch
        val editingCurve = !slicing && !stretching
        val volume = tool == Tool.Volume
        val points = if (volume) level else pan
        val default = if (volume) 1f else 0.5f
        val curve = points.ifEmpty { listOf(Knot(0f, default), Knot(1f, default)) }
        fun setCurve(next: List<Knot>) {
            if (volume) level = next else pan = next
        }
        Column(Modifier.fillMaxSize().padding(horizontal = 14.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(clip.name, Modifier.weight(1f), color = Ink.TextPrimary, fontSize = 16.sp,
                    fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Row(Modifier.widthIn(max = 360.dp).horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Tool.entries.forEach { option ->
                        if (clip.audioFilePath != null || option == Tool.Volume || option == Tool.Pan) {
                            Action(option.name, tool == option) { tool = option }
                        }
                    }
                }
            }
            val hint = when (tool) {
                Tool.Volume -> "Volume • 0–100%    Ketuk untuk menambah titik, tahan untuk menghapus"
                Tool.Pan -> "Pan • Kiri di bawah, kanan di atas    Ketuk untuk menambah titik"
                Tool.Slice -> "Ketuk bagian gelombang untuk menyusun ulang • ${order.size}/$count"
                Tool.Stretch -> "Durasi %.2f → %.2f beat • Pitch tetap".format(clip.lengthBeats, clip.lengthBeats * ratio)
            }
            Text(hint, color = Ink.TextSecondary, fontSize = 11.sp, maxLines = 1)
            Canvas(Modifier.fillMaxWidth().weight(1f).clip(RoundedCornerShape(16.dp))
                .background(Ink.BgSurface).pointerInput(tool, count, order, points) {
                    detectTapGestures(
                        onLongPress = { pos ->
                            if (editingCurve) {
                                val x = pos.x / size.width
                                val nearest = points.minByOrNull { abs(it.x - x) }
                                if (nearest != null && abs(nearest.x - x) < 0.05f && nearest.x > 0 && nearest.x < 1)
                                    setCurve(points - nearest)
                            }
                        },
                        onTap = { pos ->
                            val x = (pos.x / size.width).coerceIn(0f, 1f)
                            if (slicing && order.size < count) {
                                order = order + (x * count).toInt().coerceAtMost(count - 1)
                            } else if (editingCurve) {
                                val snapped = (x * 32).roundToInt() / 32f
                                val y = (1f - pos.y / size.height).coerceIn(0f, 1f)
                                setCurve((curve.filterNot { abs(it.x - snapped) < 0.001f } +
                                    Knot(snapped, y)).sortedBy { it.x })
                            }
                        }
                    )
                }) {
                val w = size.width
                val h = size.height
                val divisions = if (slicing) count else 8
                for (i in 1 until divisions) {
                    val x = w * i / divisions
                    drawLine(Ink.BorderLight, Offset(x, 0f), Offset(x, h), 1.dp.toPx())
                }
                drawLine(Ink.BorderLight, Offset(0f, h/2), Offset(w, h/2))
                clip.waveformPeaks.forEachIndexed { i, peak ->
                    val dx = w / clip.waveformPeaks.size
                    val x = dx * (i + 0.5f)
                    val amplitude = h * 0.46f * peak
                    drawLine(Ink.NeonViolet.copy(alpha = if (editingCurve) 0.35f else 0.95f),
                        Offset(x, h/2 - amplitude), Offset(x, h/2 + amplitude), dx * 0.72f)
                }
                if (slicing) {
                    for (part in order.distinct()) {
                        drawRect(Ink.Teal.copy(alpha = 0.22f), Offset(w * part / count, 0f),
                            androidx.compose.ui.geometry.Size(w / count, h))
                    }
                }
                if (editingCurve) {
                    fun position(p: Knot) = Offset(p.x * w, (1f - p.y) * h)
                    curve.zipWithNext { a, b -> drawLine(Ink.Teal, position(a), position(b), 3.dp.toPx()) }
                    curve.forEach { drawCircle(Ink.TextPrimary, 5.dp.toPx(), position(it)) }
                }
            }
            if (stretching) {
                Slider(value = ratio, onValueChange = { ratio = it }, valueRange = 0.5f..2f,
                    steps = 29, enabled = !busy, modifier = Modifier.height(30.dp))
            }
            Row(Modifier.horizontalScroll(rememberScrollState()),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                when {
                    slicing -> {
                        for (n in listOf(2, 4, 8, 16)) {
                            Action("$n", n == count) {
                                count = n
                                order = emptyList()
                            }
                        }
                        Action("Reset") { order = emptyList() }
                        val sequence = order + (order.size until count)
                        Action("Slice  " + sequence.joinToString(" · ") { (it + 1).toString() }, true) {
                            vm.sliceAudio(track.id, clip, count, sequence)
                        }
                    }
                    stretching -> {
                        for (factor in listOf(0.5f, 1f, 1.5f, 2f)) {
                            Action("$factor×", ratio == factor) { ratio = factor }
                        }
                        if (busy || ratio == 1f) {
                            Text(if (busy) "Memproses…" else "100% • Asli", color = Ink.TextSecondary, fontSize = 12.sp)
                        } else {
                            Action("Stretch ${(ratio * 100).roundToInt()}%", true) {
                                vm.stretchAudio(track.id, clip, ratio)
                            }
                        }
                    }
                    else -> {
                        Action("Reset") { setCurve(emptyList()) }
                        Action(if (volume) "Fade in" else "L → R") { setCurve(listOf(Knot(0f, 0f), Knot(1f, 1f))) }
                        Action(if (volume) "Fade out" else "R → L") { setCurve(listOf(Knot(0f, 1f), Knot(1f, 0f))) }
                        Action("Apply curves", true) {
                            vm.applyClipEdit(track.id, clip, listOf(clip.copy(levelCurve = level, panCurve = pan)))
                        }
                    }
                }
            }
        }
    }
}
