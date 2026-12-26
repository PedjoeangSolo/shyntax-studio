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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import studio.shyntax.soundcraft.model.EffectType
import studio.shyntax.soundcraft.model.FxChainPreset
import studio.shyntax.soundcraft.model.PluginInsert
import studio.shyntax.soundcraft.model.PresetLibrary
import studio.shyntax.soundcraft.model.Session
import studio.shyntax.soundcraft.model.Track
import studio.shyntax.soundcraft.model.effectParamSpecs
import studio.shyntax.soundcraft.ui.theme.StudioColors

@Composable
fun PluginRackView(
    session: Session,
    selectedTrack: Track?,
    onSelectTrack: (String) -> Unit,
    onAddInsert: (String, EffectType) -> Unit,
    onRemoveInsert: (String, String) -> Unit,
    onToggleBypass: (String, String) -> Unit,
    onUpdateParam: (String, String, String, Float) -> Unit,
    onApplyPreset: (String, FxChainPreset) -> Unit
) {
    val track = selectedTrack ?: session.tracks.firstOrNull() ?: return
    val accent = Color(track.colorHex)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(StudioColors.BgCanvas)
            .padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // Track selector bar + Add FX buttons
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(8.dp))
                .background(StudioColors.BgPanel)
                .border(1.dp, StudioColors.Border, RoundedCornerShape(8.dp))
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text("CHANNEL:", color = StudioColors.TextMuted, fontSize = 9.sp, fontWeight = FontWeight.Bold)
            session.tracks.forEach { t ->
                val sel = t.id == track.id
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(if (sel) Color(t.colorHex).copy(alpha = 0.25f) else StudioColors.BgControl)
                        .border(1.dp, if (sel) Color(t.colorHex) else StudioColors.Border, RoundedCornerShape(6.dp))
                        .clickable { onSelectTrack(t.id) }
                        .padding(horizontal = 9.dp, vertical = 5.dp)
                ) {
                    Text(
                        text = t.name,
                        color = if (sel) Color(t.colorHex) else StudioColors.TextSecondary,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
            Box(Modifier.width(1.dp).height(20.dp).background(StudioColors.Border))
            Text("ADD FX:", color = StudioColors.TextMuted, fontSize = 9.sp, fontWeight = FontWeight.Bold)
            EffectType.entries.forEach { fxType ->
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(StudioColors.BgElevated)
                        .border(1.dp, StudioColors.TealDark, RoundedCornerShape(6.dp))
                        .clickable { onAddInsert(track.id, fxType) }
                        .padding(horizontal = 8.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    Icon(Icons.Default.Add, contentDescription = null, tint = StudioColors.Teal, modifier = Modifier.size(12.dp))
                    Text(fxType.label, color = StudioColors.Teal, fontSize = 10.sp, fontWeight = FontWeight.Medium)
                }
            }
        }

        // One-tap FX Chain Presets bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(8.dp))
                .background(StudioColors.BgSurface)
                .border(1.dp, StudioColors.Border, RoundedCornerShape(8.dp))
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text("PRESETS:", color = StudioColors.SoloAmber, fontSize = 9.sp, fontWeight = FontWeight.Bold)
            PresetLibrary.fxChainPresets.forEach { preset ->
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(StudioColors.BgElevated)
                        .border(1.dp, StudioColors.SoloAmber.copy(alpha = 0.55f), RoundedCornerShape(6.dp))
                        .clickable { onApplyPreset(track.id, preset) }
                        .padding(horizontal = 9.dp, vertical = 4.dp)
                ) {
                    Text(
                        text = "${preset.name} · ${preset.category}",
                        color = StudioColors.TextPrimary,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }

        // Inserts Horizontal Rack
        if (track.inserts.isEmpty()) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(StudioColors.BgPanel)
                    .border(1.dp, StudioColors.Border, RoundedCornerShape(10.dp)),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "Belum ada plugin insert pada '${track.name}'. Ketuk salah satu FX di atas untuk menambahkan.",
                    color = StudioColors.TextSecondary,
                    fontSize = 12.sp
                )
            }
        } else {
            Row(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                track.inserts.forEach { insert ->
                    PluginModuleCard(
                        insert = insert,
                        accent = accent,
                        onToggleBypass = { onToggleBypass(track.id, insert.id) },
                        onRemove = { onRemoveInsert(track.id, insert.id) },
                        onParamChange = { k, v -> onUpdateParam(track.id, insert.id, k, v) }
                    )
                }
            }
        }
    }
}

@Composable
private fun PluginModuleCard(
    insert: PluginInsert,
    accent: Color,
    onToggleBypass: () -> Unit,
    onRemove: () -> Unit,
    onParamChange: (String, Float) -> Unit
) {
    val active = !insert.bypassed
    val cardColor = if (active) accent else StudioColors.TextMuted
    Column(
        modifier = Modifier
            .width(230.dp)
            .fillMaxHeight()
            .clip(RoundedCornerShape(10.dp))
            .background(StudioColors.BgPanel)
            .border(1.dp, if (active) cardColor.copy(alpha = 0.7f) else StudioColors.Border, RoundedCornerShape(10.dp))
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(28.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(if (active) StudioColors.Teal.copy(alpha = 0.22f) else StudioColors.BgControl)
                    .clickable(onClick = onToggleBypass),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.PowerSettingsNew,
                    contentDescription = "Bypass",
                    tint = if (active) StudioColors.Teal else StudioColors.TextMuted,
                    modifier = Modifier.size(16.dp)
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = insert.type.label,
                    color = if (active) StudioColors.TextPrimary else StudioColors.TextMuted,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = if (active) "Active" else "Bypassed",
                    color = if (active) StudioColors.Teal else StudioColors.TextMuted,
                    fontSize = 9.sp
                )
            }
            Icon(
                imageVector = Icons.Default.Close,
                contentDescription = "Remove FX",
                tint = StudioColors.TextMuted,
                modifier = Modifier.size(16.dp).clickable(onClick = onRemove)
            )
        }

        Box(modifier = Modifier.fillMaxWidth().height(1.dp).background(StudioColors.Border))

        effectParamSpecs(insert.type).forEach { spec ->
            val currentVal = insert.params[spec.key] ?: spec.defaultValue
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(spec.label, color = StudioColors.TextSecondary, fontSize = 10.sp)
                    Text(
                        text = if (spec.unit == ":1") "%.1f%s".format(currentVal, spec.unit)
                        else "%.0f %s".format(currentVal, spec.unit),
                        color = if (active) StudioColors.TextPrimary else StudioColors.TextMuted,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
                Slider(
                    value = currentVal,
                    onValueChange = { onParamChange(spec.key, it) },
                    valueRange = spec.min..spec.max,
                    colors = SliderDefaults.colors(
                        thumbColor = if (active) cardColor else StudioColors.TextMuted,
                        activeTrackColor = if (active) cardColor else StudioColors.TextMuted,
                        inactiveTrackColor = StudioColors.BgCanvas
                    )
                )
            }
        }
        Spacer(Modifier.weight(1f))
    }
}
