package de.luma.gallery.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.clickable
import androidx.compose.foundation.background
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import de.luma.gallery.R

/** Ein rundes Werkzeug. [selected] ist null, wenn ein Tipp sofort etwas tut (Drehen) statt etwas auszuwählen. */
internal class EditorTool(val icon: ImageVector, val label: String, val selected: Boolean? = null, val changed: Boolean = false,
    val enabled: Boolean = true, val onClick: () -> Unit)

/** Beschriftung unter einem Symbol: der Platz ist fest, darum wächst sie nur wenig mit der Schriftgröße; sonst stünden kurze Wörter riesig neben klein gequetschten. */
@Composable
private fun ToolLabel(text: String, color: Color) {
    val density = LocalDensity.current
    CompositionLocalProvider(LocalDensity provides Density(density.density, density.fontScale.coerceAtMost(1.2f)), LocalContentColor provides color) {
        FitText(text, MaterialTheme.typography.labelMedium, Modifier.fillMaxWidth(), TextAlign.Center)
    }
}

@Composable
private fun RoundTool(tool: EditorTool, size: androidx.compose.ui.unit.Dp) {
    val strings = appStrings(); val tick = rememberTick()
    val colors = MaterialTheme.colorScheme; val chosen = tool.selected == true
    val press = { if (!chosen) tick(); tool.onClick() }
    Column(Modifier.width(76.dp).clip(RoundedCornerShape(16.dp))
        .semantics(mergeDescendants = true) { if (tool.changed) stateDescription = strings.getString(R.string.tool_changed) }
        .then(if (tool.selected != null) Modifier.selectable(chosen, tool.enabled, Role.Tab, press) else Modifier.clickable(tool.enabled, role = Role.Button, onClick = press))
        .alpha(if (tool.enabled) 1f else .38f).padding(horizontal = 2.dp, vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Surface(Modifier.size(size), shape = CircleShape, color = if (chosen) colors.primary else colors.surfaceContainerHighest,
            contentColor = if (chosen) colors.onPrimary else colors.onSurface,
            border = if (tool.changed && !chosen) BorderStroke(2.dp, colors.primary) else null) {
            Box(contentAlignment = Alignment.Center) { Icon(tool.icon, null, Modifier.size(22.dp)) }
        }
        ToolLabel(tool.label, if (chosen || tool.changed) colors.primary else colors.onSurfaceVariant)
    }
}

/** Werkzeuge eines Bereichs: am Handy eine Reihe zum Wischen, am Tablet neben dem Bild alle auf einmal. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun EditorToolRow(tools: List<EditorTool>) {
    val layout = LocalEditorLayout.current
    val size = if (layout == EditorLayout.LOW) 42.dp else 50.dp
    if (layout == EditorLayout.LARGE) FlowRow(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 8.dp).selectableGroup(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        tools.forEach { RoundTool(it, size) }
    } else {
        val scroll = rememberScrollState()
        val chosen = tools.indexOfFirst { it.selected == true }
        val width = with(LocalDensity.current) { 76.dp.roundToPx() }
        // Das gewählte Werkzeug samt Nachbar sichtbar halten, auch nach dem Drehen
        LaunchedEffect(chosen, scroll.viewportSize) {
            if (chosen >= 0 && scroll.viewportSize > 0) {
                val left = (chosen - 1).coerceAtLeast(0) * width; val right = (chosen + 2) * width
                if (left < scroll.value) scroll.animateScrollTo(left) else if (right > scroll.value + scroll.viewportSize) scroll.animateScrollTo(right - scroll.viewportSize)
            }
        }
        Row(Modifier.fillMaxWidth().fadingEdges(scroll.canScrollBackward, scroll.canScrollForward).selectableGroup().horizontalScroll(scroll)
            .padding(horizontal = 6.dp, vertical = if (layout == EditorLayout.LOW) 2.dp else 4.dp)) { tools.forEach { RoundTool(it, size) } }
    }
}

/** Die festen Bereiche des Editors: hochkant als Leiste unten, quer als Leiste am rechten Rand. */
@Composable
internal fun <T> EditorAreas(modifier: Modifier, areas: List<T>, selected: T, description: String, icon: (T) -> ImageVector, label: @Composable (T) -> String,
    onSelect: (T) -> Unit, content: @Composable (Modifier) -> Unit) {
    val rail = LocalEditorLayout.current != EditorLayout.PORTRAIT
    val group = Modifier.selectableGroup().semantics { contentDescription = description }.testTag("editor_areas")
    // Der Inhalt hat für beide Lagen nur eine Aufrufstelle, damit gespeicherter Zustand das Drehen übersteht
    Layout({
        Box { content(if (rail) Modifier.fillMaxSize() else Modifier.fillMaxWidth()) }
        Box {
            // Quer ist wenig Höhe da: die Bereiche rücken zusammen, damit auch sechs ohne Scrollen zu sehen sind
            if (rail) BoxWithConstraints { val each = ((maxHeight - 8.dp) / areas.size).coerceIn(44.dp, 60.dp)
                Column(group.width(80.dp).fillMaxHeight().verticalScroll(rememberScrollState()).padding(4.dp), verticalArrangement = Arrangement.Center) {
                    areas.forEach { AreaButton(icon(it), label(it), it == selected, Modifier.fillMaxWidth().height(each)) { onSelect(it) } }
                }
            } else Column(Modifier.fillMaxWidth()) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = .5f))
                Row(group.fillMaxWidth().padding(4.dp)) { areas.forEach { AreaButton(icon(it), label(it), it == selected, Modifier.weight(1f).heightIn(min = 54.dp)) { onSelect(it) } } }
            }
        }
    }, modifier) { (main, bar), constraints ->
        if (rail) {
            val side = bar.measure(Constraints(maxWidth = constraints.maxWidth, minHeight = constraints.maxHeight, maxHeight = constraints.maxHeight))
            val body = main.measure(Constraints.fixed((constraints.maxWidth - side.width).coerceAtLeast(0), constraints.maxHeight))
            layout(constraints.maxWidth, constraints.maxHeight) { body.placeRelative(0, 0); side.placeRelative(body.width, 0) }
        } else {
            val below = bar.measure(Constraints(minWidth = constraints.maxWidth, maxWidth = constraints.maxWidth, maxHeight = constraints.maxHeight))
            val body = main.measure(Constraints(minWidth = constraints.maxWidth, maxWidth = constraints.maxWidth, maxHeight = (constraints.maxHeight - below.height).coerceAtLeast(0)))
            layout(constraints.maxWidth, body.height + below.height) { body.placeRelative(0, 0); below.placeRelative(0, body.height) }
        }
    }
}

@Composable
private fun AreaButton(icon: ImageVector, label: String, selected: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme; val tick = rememberTick()
    Column(modifier.clip(RoundedCornerShape(16.dp)).semantics(mergeDescendants = true) {}
        .selectable(selected, role = Role.Tab) { if (!selected) tick(); onClick() }.padding(horizontal = 2.dp, vertical = 0.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(2.dp, Alignment.CenterVertically)) {
        Box(Modifier.widthIn(max = 54.dp).fillMaxWidth().height(26.dp).background(if (selected) colors.primaryContainer else Color.Transparent, RoundedCornerShape(50)), contentAlignment = Alignment.Center) {
            Icon(icon, null, Modifier.size(22.dp), tint = if (selected) colors.onPrimaryContainer else colors.onSurfaceVariant)
        }
        ToolLabel(label, if (selected) colors.onSurface else colors.onSurfaceVariant)
    }
}
