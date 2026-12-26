package studio.shyntax.soundcraft.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import studio.shyntax.soundcraft.audio.BounceReport
import studio.shyntax.soundcraft.data.SavedSessionInfo
import studio.shyntax.soundcraft.model.SynthPreset
import studio.shyntax.soundcraft.model.TrackType
import studio.shyntax.soundcraft.ui.theme.StudioColors

@Composable
fun NewTrackDialog(
    onDismiss: () -> Unit,
    onCreate: (String, TrackType, SynthPreset) -> Unit
) {
    var name by remember { mutableStateOf("") }
    var type by remember { mutableStateOf(TrackType.INSTRUMENT) }
    var preset by remember { mutableStateOf(SynthPreset.SUBTRACTIVE_LEAD) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = StudioColors.BgPanel,
        title = { Text("New Track", color = StudioColors.TextPrimary, fontWeight = FontWeight.Bold) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Nama Track") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Text("Tipe Track", color = StudioColors.TextSecondary, fontSize = 11.sp)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    TrackType.entries.forEach { t ->
                        val sel = t == type
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .background(if (sel) StudioColors.NeonViolet else StudioColors.BgControl)
                                .clickable { type = t }
                                .padding(horizontal = 10.dp, vertical = 6.dp)
                        ) {
                            Text(t.label, color = if (sel) Color.White else StudioColors.TextPrimary, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
                if (type == TrackType.INSTRUMENT) {
                    Text("Preset Synth (${SynthPreset.entries.size})", color = StudioColors.TextSecondary, fontSize = 11.sp)
                    SynthPreset.entries.chunked(3).forEach { chunk ->
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            chunk.forEach { p ->
                                PresetPickChip(p.label, p == preset) { preset = p }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onCreate(name, type, preset) },
                colors = ButtonDefaults.buttonColors(containerColor = StudioColors.Teal)
            ) { Text("Create", color = Color(0xFF062621), fontWeight = FontWeight.Bold) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel", color = StudioColors.TextSecondary) }
        }
    )
}

@Composable
private fun PresetPickChip(label: String, selected: Boolean, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(5.dp))
            .background(if (selected) StudioColors.SoloAmber.copy(alpha = 0.25f) else StudioColors.BgControl)
            .border(1.dp, if (selected) StudioColors.SoloAmber else StudioColors.Border, RoundedCornerShape(5.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 4.dp)
    ) {
        Text(label, color = if (selected) StudioColors.SoloAmber else StudioColors.TextSecondary, fontSize = 10.sp)
    }
}

@Composable
fun SessionManagerDialog(
    currentName: String,
    savedSessions: List<SavedSessionInfo>,
    onDismiss: () -> Unit,
    onSave: (String) -> Unit,
    onLoad: (String) -> Unit,
    onDelete: (String) -> Unit,
    onNewEmpty: () -> Unit,
    onLoadDemo: () -> Unit
) {
    var sessionName by remember { mutableStateOf(currentName) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = StudioColors.BgPanel,
        title = { Text("Sessions (.scraft.json)", color = StudioColors.TextPrimary, fontWeight = FontWeight.Bold) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = sessionName,
                    onValueChange = { sessionName = it },
                    label = { Text("Nama Session") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Button(
                        onClick = { onSave(sessionName) },
                        colors = ButtonDefaults.buttonColors(containerColor = StudioColors.Teal),
                        modifier = Modifier.weight(1f)
                    ) { Text("Save", color = Color(0xFF062621), fontWeight = FontWeight.Bold) }
                    OutlinedButton(onClick = onNewEmpty, modifier = Modifier.weight(1f)) {
                        Text("New", color = StudioColors.TextPrimary)
                    }
                    OutlinedButton(onClick = onLoadDemo, modifier = Modifier.weight(1f)) {
                        Text("Demo", color = StudioColors.SoloAmber)
                    }
                }
                if (savedSessions.isNotEmpty()) {
                    Spacer(Modifier.height(4.dp))
                    Text("Tersimpan di perangkat:", color = StudioColors.TextMuted, fontSize = 10.sp)
                    savedSessions.forEach { info ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(6.dp))
                                .background(StudioColors.BgSurface)
                                .border(1.dp, StudioColors.Border, RoundedCornerShape(6.dp))
                                .clickable { onLoad(info.fileName) }
                                .padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(info.name, color = StudioColors.TextPrimary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                                Text("${info.bpm.toInt()} BPM · ${info.trackCount} tracks", color = StudioColors.TextMuted, fontSize = 10.sp)
                            }
                            Icon(
                                Icons.Default.Delete,
                                contentDescription = "Delete",
                                tint = StudioColors.TextMuted,
                                modifier = Modifier.clickable { onDelete(info.fileName) }
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Close", color = StudioColors.Teal) }
        }
    )
}

@Composable
fun BounceDialog(
    sampleRate: Int,
    isBouncing: Boolean,
    report: BounceReport?,
    onDismiss: () -> Unit,
    onBounce: (useLoopRange: Boolean, normalize: Boolean) -> Unit,
    onShare: (BounceReport) -> Unit
) {
    var useLoop by remember { mutableStateOf(true) }
    var normalize by remember { mutableStateOf(true) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = StudioColors.BgPanel,
        title = { Text("Bounce Mix to WAV", color = StudioColors.TextPrimary, fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Render stereo 16-bit PCM WAV (%.1f kHz).".format(sampleRate / 1000f),
                    color = StudioColors.TextSecondary,
                    fontSize = 11.sp
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = useLoop, onCheckedChange = { useLoop = it })
                    Text("Gunakan rentang Loop", color = StudioColors.TextPrimary, fontSize = 12.sp)
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = normalize, onCheckedChange = { normalize = it })
                    Text("Normalisasi Peak (-0.3 dBFS)", color = StudioColors.TextPrimary, fontSize = 12.sp)
                }
                if (isBouncing) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        CircularProgressIndicator(color = StudioColors.Teal)
                        Text("Sedang merender audio…", color = StudioColors.Teal, fontSize = 12.sp)
                    }
                }
                if (report != null) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .background(StudioColors.BgSurface)
                            .border(1.dp, StudioColors.TealDark, RoundedCornerShape(8.dp))
                            .padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text("Bounce Selesai!", color = StudioColors.Teal, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                        Text("File: ${report.file.name}", color = StudioColors.TextPrimary, fontSize = 10.sp)
                        Text(
                            text = "Durasi: %.1fs · Peak: %.1f dB · RMS: %.1f dB".format(
                                report.durationSeconds, report.peakDb, report.rmsDb
                            ),
                            color = StudioColors.TextSecondary,
                            fontFamily = FontFamily.Monospace,
                            fontSize = 10.sp
                        )
                    }
                }
            }
        },
        confirmButton = {
            if (report != null) {
                Button(
                    onClick = { onShare(report) },
                    colors = ButtonDefaults.buttonColors(containerColor = StudioColors.Teal)
                ) {
                    Icon(Icons.Default.Share, contentDescription = null, tint = Color(0xFF062621))
                    Spacer(Modifier.width(4.dp))
                    Text("Share WAV", color = Color(0xFF062621), fontWeight = FontWeight.Bold)
                }
            } else {
                Button(
                    enabled = !isBouncing,
                    onClick = { onBounce(useLoop, normalize) },
                    colors = ButtonDefaults.buttonColors(containerColor = StudioColors.Teal)
                ) {
                    Text("Bounce", color = Color(0xFF062621), fontWeight = FontWeight.Bold)
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Close", color = StudioColors.TextSecondary) }
        }
    )
}

@Composable
fun TempoDialog(
    currentBpm: Float,
    onDismiss: () -> Unit,
    onApplyBpm: (Float) -> Unit
) {
    var bpm by remember { mutableFloatStateOf(currentBpm) }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = StudioColors.BgPanel,
        title = { Text("Tempo (BPM)", color = StudioColors.TextPrimary, fontWeight = FontWeight.Bold) },
        text = {
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "${bpm.toInt()} BPM",
                    color = StudioColors.Teal,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 26.sp,
                    fontWeight = FontWeight.Bold
                )
                Slider(value = bpm, onValueChange = { bpm = it }, valueRange = 60f..200f)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(90f, 110f, 120f, 128f, 140f).forEach { preset ->
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(5.dp))
                                .background(StudioColors.BgControl)
                                .clickable { bpm = preset }
                                .padding(horizontal = 8.dp, vertical = 4.dp)
                        ) {
                            Text("${preset.toInt()}", color = StudioColors.TextPrimary, fontSize = 11.sp)
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onApplyBpm(bpm)
                    onDismiss()
                },
                colors = ButtonDefaults.buttonColors(containerColor = StudioColors.Teal)
            ) { Text("Apply", color = Color(0xFF062621), fontWeight = FontWeight.Bold) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel", color = StudioColors.TextSecondary) }
        }
    )
}
