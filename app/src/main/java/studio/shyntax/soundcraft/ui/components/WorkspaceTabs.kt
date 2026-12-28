package studio.shyntax.soundcraft.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import studio.shyntax.soundcraft.model.WorkspaceTab
import studio.shyntax.soundcraft.ui.theme.StudioColors as Ink

@Composable
fun WorkspaceTabs(active: WorkspaceTab, select: (WorkspaceTab) -> Unit) {
    BoxWithConstraints(Modifier.fillMaxWidth().background(Ink.BgPanel)) {
        val width = (maxWidth / WorkspaceTab.entries.size).coerceAtLeast(88.dp)
        Row(Modifier.horizontalScroll(rememberScrollState())) {
            WorkspaceTab.entries.forEach { tab ->
                val icon = when (tab) {
                    WorkspaceTab.EDIT -> Icons.Rounded.ViewTimeline
                    WorkspaceTab.SHAPE -> Icons.Rounded.Gesture
                    WorkspaceTab.DRUMS -> Icons.Rounded.GridView
                    WorkspaceTab.PIANO -> Icons.Rounded.Piano
                    WorkspaceTab.MIX -> Icons.Rounded.Tune
                    WorkspaceTab.LIBRARY -> Icons.Rounded.LibraryMusic
                }
                val current = active == tab
                val tint = if (current) Ink.Accent else Ink.TextSecondary
                Box(Modifier.width(width).height(40.dp)
                    .background(if (current) Ink.BgSurface else Ink.BgPanel)
                    .semantics { selected = current }
                    .clickable(role = Role.Tab) { select(tab) }, contentAlignment = Alignment.Center) {
                    Row(verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                        Icon(icon, null, Modifier.size(17.dp), tint = tint)
                        Text(tab.label, color = tint, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                    }
                    if (current) Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(2.dp).background(tint))
                }
            }
        }
    }
}
