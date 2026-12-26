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
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.PowerSettingsNew
import androidx.compose.material3.Icon
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import studio.shyntax.soundcraft.model.EffectType
import studio.shyntax.soundcraft.model.FxChainPreset
import studio.shyntax.soundcraft.model.PluginInsert
import studio.shyntax.soundcraft.model.PresetLibrary
import studio.shyntax.soundcraft.model.SynthPreset
import studio.shyntax.soundcraft.model.Track
import studio.shyntax.soundcraft.model.TrackType
import studio.shyntax.soundcraft.model.effectParamSpecs
import studio.shyntax.soundcraft.ui.theme.StudioColors

/**
 * FL Studio Mobile-style right-side slide-out Instrument & FX Rack Drawer.
 * Gives live control over Rust MiniSynth/SuperSaw/3xOsc parameters AND stacked FX modules.
 */
@Composable
fun FlRackDrawer(
    track: Track?,
    onClose: () -> Unit,
    onChangePreset: (String, SynthPreset) -> Unit,
    onUpdateTrack: (String, (Track) -> Track) -> Unit,
    onAddInsert: (String, EffectType) -> Unit,
    onRemoveInsert: (String, String) -> Unit,
    onToggleBypass: (String, String) -> Unit,
    onUpdateParam: (String, String, String, Float) -> Unit,
    onApplyFxPreset: (String, FxChainPreset) -> Unit
) {
    if (track == null) return
    val accent = Color(track.colorHex)

    Column(
        modifier = Modifier
            .width(300.dp)
            .fillMaxHeight()
            .background(StudioColors.BgPanel)
            .border(1.dp, StudioColors.Border)
    ) {
        // Drawer Header
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(StudioColors.BgSurface)
                .border(0.5.dp, StudioColors.Border)
                .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box(
                modifier = Modifier
                    .width(4.dp)
                    .height(22.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(accent)
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "CHANNEL RACK",
                    color = StudioColors.FlOrange,
                    fontSize = 8.5.sp,
                    fontWeight = FontWeight.ExtraBold,
                    letterSpacing = 1.sp
                )
                Text(
                    text = "${track.name} (${track.type.label})",
                    color = StudioColors.TextPrimary,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Icon(
                imageVector = Icons.Default.Close,
                contentDescription = "Close Rack",
                tint = StudioColors.TextSecondary,
                modifier = Modifier
                    .size(18.dp)
                    .clickable(onClick = onClose)
            )
        }

        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Synth Module Card (MiniSynth / SuperSaw / 3xOsc)
            if (track.type == TrackType.INSTRUMENT) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .background(StudioColors.BgSurface)
                        .border(1.dp, StudioColors.FlOrange.copy(alpha = 0.55f), RoundedCornerShape(8.dp))
                        .padding(10.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("SYNTH MODULE (RUST)", color = StudioColors.FlOrange, fontSize = 9.5.sp, fontWeight = FontWeight.ExtraBold)
                        Text(track.synthPreset.label, color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                    }

                    // Preset selector strip
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        SynthPreset.entries.forEach { p ->
                            val sel = p == track.synthPreset
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(5.dp))
                                    .background(if (sel) StudioColors.FlOrange else StudioColors.BgPanel)
                                    .border(1.dp, if (sel) StudioColors.FlOrange else StudioColors.Border, RoundedCornerShape(5.dp))
                                    .clickable { onChangePreset(track.id, p) }
                                    .padding(horizontal = 7.dp, vertical = 4.dp)
                            ) {
                                Text(
                                    text = p.label,
                                    color = if (sel) Color(0xFF1A0D02) else StudioColors.TextSecondary,
                                    fontSize = 9.5.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }

                    RackSliderRow("Cutoff", track.synthCutoff, 0.05f..1f, "${(track.synthCutoff * 100).toInt()}%", StudioColors.FlOrange) { v ->
                        onUpdateTrack(track.id) { it.copy(synthCutoff = v) }
                    }
                    RackSliderRow("Resonance", track.synthResonance, 0f..0.85f, "${(track.synthResonance * 100).toInt()}%", StudioColors.FlOrange) { v ->
                        onUpdateTrack(track.id) { it.copy(synthResonance = v) }
                    }
                    RackSliderRow("Detune", track.synthDetune, 0f..1f, "${(track.synthDetune * 100).toInt()}%", StudioColors.NeonCyan) { v ->
                        onUpdateTrack(track.id) { it.copy(synthDetune = v) }
                    }
                    RackSliderRow("Attack", track.synthAttack, 0.003f..0.8f, "${(track.synthAttack * 1000).toInt()}ms", StudioColors.PlayGreen) { v ->
                        onUpdateTrack(track.id) { it.copy(synthAttack = v) }
                    }
                    RackSliderRow("Release", track.synthRelease, 0.03f..1.5f, "${(track.synthRelease * 1000).toInt()}ms", StudioColors.PlayGreen) { v ->
                        onUpdateTrack(track.id) { it.copy(synthRelease = v) }
                    }
                }
            }

            // 1-Tap FX Presets
            Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                Text("FX PRESETS", color = StudioColors.TextMuted, fontSize = 9.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.8.sp)
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    PresetLibrary.fxChainPresets.forEach { preset ->
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(5.dp))
                                .background(StudioColors.BgSurface)
                                .border(1.dp, StudioColors.FlOrange.copy(alpha = 0.5f), RoundedCornerShape(5.dp))
                                .clickable { onApplyFxPreset(track.id, preset) }
                                .padding(horizontal = 8.dp, vertical = 4.dp)
                        ) {
                            Text(preset.name, color = StudioColors.TextPrimary, fontSize = 9.5.sp, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }

            // Add FX Module strip
            Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                Text("ADD FX MODULE", color = StudioColors.TextMuted, fontSize = 9.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.8.sp)
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    EffectType.entries.forEach { fxType ->
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(5.dp))
                                .background(StudioColors.BgElevated)
                                .border(1.dp, StudioColors.BorderLight, RoundedCornerShape(5.dp))
                                .clickable { onAddInsert(track.id, fxType) }
                                .padding(horizontal = 7.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            Icon(Icons.Default.Add, contentDescription = null, tint = StudioColors.PlayGreen, modifier = Modifier.size(11.dp))
                            Text(fxType.label, color = StudioColors.TextPrimary, fontSize = 9.5.sp)
                        }
                    }
                }
            }

            // Stacked FX Modules
            if (track.inserts.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .background(StudioColors.BgCanvas)
                        .border(1.dp, StudioColors.Border, RoundedCornerShape(8.dp))
                        .padding(14.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "Belum ada modul FX. Tambah di atas atau pilih preset.",
                        color = StudioColors.TextMuted,
                        fontSize = 10.sp
                    )
                }
            } else {
                track.inserts.forEach { ins ->
                    RackFxCard(
                        insert = ins,
                        accent = accent,
                        onToggleBypass = { onToggleBypass(track.id, ins.id) },
                        onRemove = { onRemoveInsert(track.id, ins.id) },
                        onParamChange = { k, v -> onUpdateParam(track.id, ins.id, k, v) }
                    )
                }
            }
            Spacer(Modifier.height(12.dp))
        }
    }
}

@Composable
private fun RackFxCard(
    insert: PluginInsert,
    accent: Color,
    onToggleBypass: () -> Unit,
    onRemove: () -> Unit,
    onParamChange: (String, Float) -> Unit
) {
    val active = !insert.bypassed
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .background(StudioColors.BgSurface)
            .border(1.dp, if (active) accent.copy(alpha = 0.6f) else StudioColors.Border, RoundedCornerShape(8.dp))
            .padding(9.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(22.dp)
                    .clip(RoundedCornerShape(4.dp))
                    .background(if (active) StudioColors.PlayGreen.copy(alpha = 0.22f) else StudioColors.BgPanel)
                    .clickable(onClick = onToggleBypass),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    Icons.Default.PowerSettingsNew,
                    contentDescription = "Bypass",
                    tint = if (active) StudioColors.PlayGreen else StudioColors.TextMuted,
                    modifier = Modifier.size(13.dp)
                )
            }
            Text(
                text = insert.type.label,
                color = if (active) Color.White else StudioColors.TextMuted,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.weight(1f)
            )
            Icon(
                Icons.Default.Close,
                contentDescription = "Remove",
                tint = StudioColors.TextMuted,
                modifier = Modifier.size(14.dp).clickable(onClick = onRemove)
            )
        }

        effectParamSpecs(insert.type).forEach { spec ->
            val currentVal = insert.params[spec.key] ?: spec.defaultValue
            val formatted = when {
                spec.unit == ":1" -> "%.1f:1".format(currentVal)
                spec.max <= 2.5f && spec.unit.isEmpty() -> "%.2f".format(currentVal)
                else -> "%.0f %s".format(currentVal, spec.unit)
            }
            RackSliderRow(
                label = spec.label,
                value = currentVal,
                range = spec.min..spec.max,
                readout = formatted,
                accent = if (active) accent else StudioColors.TextMuted,
                onChange = { onParamChange(spec.key, it) }
            )
        }
    }
}

@Composable
private fun RackSliderRow(
    label: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    readout: String,
    accent: Color,
    onChange: (Float) -> Unit
) {
    Column {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(label, color = StudioColors.TextSecondary, fontSize = 9.5.sp)
            Text(readout, color = StudioColors.TextPrimary, fontFamily = FontFamily.Monospace, fontSize = 9.5.sp)
        }
        Slider(
            value = value.coerceIn(range.start, range.endInclusive),
            onValueChange = onChange,
            valueRange = range,
            colors = SliderDefaults.colors(
                thumbColor = accent,
                activeTrackColor = accent,
                inactiveTrackColor = StudioColors.BgCanvas
            ),
            modifier = Modifier.height(22.dp)
        )
    }
}
