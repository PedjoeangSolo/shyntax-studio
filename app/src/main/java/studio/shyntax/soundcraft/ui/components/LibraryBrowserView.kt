package studio.shyntax.soundcraft.ui.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.LibraryMusic
import androidx.compose.material.icons.filled.Loop
import androidx.compose.material.icons.filled.Piano
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import studio.shyntax.soundcraft.R
import studio.shyntax.soundcraft.data.AudioLibraryItem
import studio.shyntax.soundcraft.ui.theme.StudioColors

@Composable
fun LibraryBrowserView(
    items: List<AudioLibraryItem>,
    onPreview: (AudioLibraryItem) -> Unit,
    onInsertToTimeline: (AudioLibraryItem) -> Unit,
    onLoadDemo: (String) -> Unit
) {
    var selectedCategory by remember { mutableStateOf("All") }
    var query by remember { mutableStateOf("") }

    val categories = listOf("All", "Drums", "Loops", "Instruments")
    val filtered = remember(items, selectedCategory, query) {
        items.filter { item ->
            val catOk = selectedCategory == "All" || item.category.equals(selectedCategory, ignoreCase = true)
            val q = query.trim().lowercase()
            val qOk = q.isEmpty() ||
                item.name.lowercase().contains(q) ||
                item.tags.any { it.lowercase().contains(q) } ||
                (item.key?.lowercase()?.contains(q) == true)
            catOk && qOk
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(StudioColors.BgCanvas)
            .padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // Header: Brand mark, category filter chips, search
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .background(StudioColors.BgPanel)
                .border(1.dp, StudioColors.Border, RoundedCornerShape(10.dp))
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Image(
                painter = painterResource(id = R.drawable.ic_soundcraft_mark),
                contentDescription = "SoundCraft Library",
                modifier = Modifier.size(28.dp)
            )
            Column {
                Text(
                    text = "Shyntax Audio Library",
                    color = StudioColors.TextPrimary,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "44.1 kHz WAV offline (${items.size} aset)",
                    color = StudioColors.TextMuted,
                    fontSize = 9.sp
                )
            }

            Spacer(Modifier.width(8.dp))

            categories.forEach { cat ->
                val sel = selectedCategory == cat
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(7.dp))
                        .then(
                            if (sel) {
                                Modifier
                                    .background(StudioColors.PrimaryGradient)
                                    .border(1.dp, StudioColors.NeonCyan.copy(alpha = 0.65f), RoundedCornerShape(7.dp))
                            } else {
                                Modifier
                                    .background(StudioColors.BgControl)
                                    .border(1.dp, StudioColors.Border, RoundedCornerShape(7.dp))
                            }
                        )
                        .clickable { selectedCategory = cat }
                        .padding(horizontal = 10.dp, vertical = 6.dp)
                ) {
                    Text(
                        text = cat,
                        color = if (sel) Color.White else StudioColors.TextSecondary,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            Spacer(Modifier.weight(1f))

            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                placeholder = { Text("Cari sample / loop…", fontSize = 11.sp) },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, modifier = Modifier.size(16.dp)) },
                singleLine = true,
                modifier = Modifier.width(200.dp)
            )
        }

        // Demo Sessions quick bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(8.dp))
                .background(StudioColors.BgSurface)
                .border(1.dp, StudioColors.Border, RoundedCornerShape(8.dp))
                .padding(horizontal = 12.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(Icons.Default.LibraryMusic, contentDescription = null, tint = StudioColors.SoloAmber, modifier = Modifier.size(16.dp))
            Text("DEMO SESSIONS:", color = StudioColors.SoloAmber, fontSize = 10.sp, fontWeight = FontWeight.Bold)
            listOf(
                "nightingale" to "Nightingale (118 BPM)",
                "lofi" to "Jakarta Lo-Fi (85 BPM)",
                "house" to "Club House (124 BPM)"
            ).forEach { (id, label) ->
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(StudioColors.BgElevated)
                        .border(1.dp, StudioColors.SoloAmber.copy(alpha = 0.6f), RoundedCornerShape(6.dp))
                        .clickable { onLoadDemo(id) }
                        .padding(horizontal = 9.dp, vertical = 4.dp)
                ) {
                    Text(label, color = StudioColors.TextPrimary, fontSize = 10.sp, fontWeight = FontWeight.SemiBold)
                }
            }
        }

        // Grid of samples / loops / instruments
        LazyVerticalGrid(
            columns = GridCells.Adaptive(minSize = 215.dp),
            modifier = Modifier.weight(1f).fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(filtered, key = { it.id }) { item ->
                LibraryItemCard(
                    item = item,
                    onPreview = { onPreview(item) },
                    onInsert = { onInsertToTimeline(item) }
                )
            }
        }
    }
}

@Composable
private fun LibraryItemCard(
    item: AudioLibraryItem,
    onPreview: () -> Unit,
    onInsert: () -> Unit
) {
    val accent = when (item.category) {
        "Drums" -> StudioColors.RecordRed
        "Loops" -> StudioColors.Teal
        "Instruments" -> StudioColors.SoloAmber
        else -> StudioColors.MuteBlue
    }
    val icon = when (item.category) {
        "Drums" -> Icons.Default.GraphicEq
        "Loops" -> Icons.Default.Loop
        else -> Icons.Default.Piano
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(9.dp))
            .background(StudioColors.BgPanel)
            .border(1.dp, StudioColors.Border, RoundedCornerShape(9.dp))
            .clickable(onClick = onPreview)
            .padding(10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Box(
            modifier = Modifier
                .size(34.dp)
                .clip(RoundedCornerShape(7.dp))
                .background(accent.copy(alpha = 0.2f))
                .border(1.dp, accent.copy(alpha = 0.6f), RoundedCornerShape(7.dp)),
            contentAlignment = Alignment.Center
        ) {
            Icon(icon, contentDescription = null, tint = accent, modifier = Modifier.size(18.dp))
        }

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = item.name,
                color = StudioColors.TextPrimary,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            val meta = buildString {
                append(item.category)
                item.bpm?.let { append(" · ${it} BPM") }
                item.key?.let { append(" · Key $it") }
                append(" · %.1fs".format(item.durationSec))
            }
            Text(
                text = meta,
                color = StudioColors.TextMuted,
                fontFamily = FontFamily.Monospace,
                fontSize = 9.sp,
                maxLines = 1
            )
        }

        // Play audition button
        Box(
            modifier = Modifier
                .size(28.dp)
                .clip(RoundedCornerShape(6.dp))
                .background(StudioColors.BgElevated)
                .clickable(onClick = onPreview),
            contentAlignment = Alignment.Center
        ) {
            Icon(Icons.Default.PlayArrow, contentDescription = "Preview", tint = StudioColors.Teal, modifier = Modifier.size(16.dp))
        }

        // Insert to timeline
        Box(
            modifier = Modifier
                .size(28.dp)
                .clip(RoundedCornerShape(6.dp))
                .background(accent)
                .clickable(onClick = onInsert),
            contentAlignment = Alignment.Center
        ) {
            Icon(Icons.Default.Add, contentDescription = "Add to Timeline", tint = Color(0xFF0A0C10), modifier = Modifier.size(16.dp))
        }
    }
}
