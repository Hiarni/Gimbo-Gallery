package de.luma.gallery.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import de.luma.gallery.R

@Composable
fun EditorPanes(modifier: Modifier, preview: @Composable (Modifier) -> Unit, controls: @Composable (Modifier) -> Unit) {
    val strings = appStrings()
    var fraction by rememberSaveable { mutableFloatStateOf(.44f) }
    val density = LocalDensity.current
    BoxWithConstraints(modifier.fillMaxWidth()) {
        val windowWidth = maxWidth
        val windowHeight = maxHeight
        val wide = maxWidth >= 840.dp || maxWidth > maxHeight * 1.5f
        // Querformat: Vorschau links, Bedienfeld rechts auf der Daumenseite
        val panelWidth = (windowWidth*.4f).coerceIn(minOf(300.dp,windowWidth*.5f),420.dp)
        val heightPx = with(density) { windowHeight.toPx() }.coerceAtLeast(1f)
        val minimum = minOf(150.dp, (windowHeight-80.dp).coerceAtLeast(0.dp))
        val panelHeight = (windowHeight*fraction).coerceIn(minimum,windowHeight)
        // Vorschau und Bedienfeld haben für beide Lagen nur eine Aufrufstelle: gespeicherter Zustand und Dateiauswahl hängen an ihr
        // und gingen beim Drehen sonst verloren (offener Dialog, getippter Text, gewählte Datei)
        Box(if (wide) Modifier.fillMaxSize().padding(start=4.dp,end=panelWidth+16.dp,bottom=8.dp) else Modifier.fillMaxSize().padding(bottom=(panelHeight+8.dp).coerceAtMost(windowHeight))) {
            preview(Modifier.fillMaxSize())
        }
        Surface((if (wide) Modifier.align(Alignment.TopEnd).padding(end=8.dp,bottom=8.dp).width(panelWidth).fillMaxHeight()
            else Modifier.align(Alignment.BottomCenter).padding(horizontal=8.dp).padding(bottom=8.dp).fillMaxWidth().height(panelHeight).snackbarClearance()).testTag("editor_controls"),
            shape=RoundedCornerShape(20.dp),color=MaterialTheme.colorScheme.surfaceContainer) {
            Column {
                if (!wide) Box(Modifier.fillMaxWidth().height(20.dp)
                    .semantics {
                        contentDescription=strings.getString(R.string.editor_panel)
                        customActions=listOf(
                            CustomAccessibilityAction(strings.getString(R.string.expand_tools)) {fraction=.78f;true},
                            CustomAccessibilityAction(strings.getString(R.string.collapse_tools)) {fraction=.3f;true})
                    }
                    .draggable(rememberDraggableState {delta->fraction=(fraction-delta/heightPx).coerceIn(.26f,.8f)},Orientation.Vertical)
                    .clickable {fraction=if(fraction<.6f) .78f else .44f},contentAlignment=Alignment.Center) {
                    Box(Modifier.width(36.dp).height(4.dp).background(MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha=.4f),RoundedCornerShape(50)))
                }
                controls(Modifier.weight(1f).fillMaxWidth())
            }
        }
    }
}

// Gemeinsame Kopfzeile von Foto- und Videoeditor: Verlauf, Vergleich und Sichern stehen immer an derselben Stelle
@Composable
internal fun EditorTopBar(title: String, subtitle: String, onBack: () -> Unit,
    canUndo: Boolean, canRedo: Boolean, onUndo: () -> Unit, onRedo: () -> Unit,
    compare: Boolean? = null, onCompare: () -> Unit = {},
    projectLinked: Boolean, projectEnabled: Boolean, onProject: () -> Unit,
    exportEnabled: Boolean, onExport: () -> Unit) {
    val strings = appStrings()
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        // Auf schmalen Handys hat der Titel neben den Knöpfen keinen Platz; die Ansicht nennt ihn dann nur der Bildschirmleser
        val showTitle = maxWidth >= 480.dp
        Row(Modifier.fillMaxWidth().heightIn(min=56.dp).padding(horizontal=2.dp).semantics { paneTitle = title },
            verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) { Icon(LumaIcons.ArrowBack, strings.getString(R.string.back)) }
            if (showTitle) Column(Modifier.weight(1f).padding(horizontal=4.dp)) {
                Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(subtitle, style = MaterialTheme.typography.labelSmall, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            } else Spacer(Modifier.weight(1f))
            IconButton(onClick = onUndo, enabled = canUndo) { Icon(LumaIcons.Undo, strings.getString(R.string.undo)) }
            IconButton(onClick = onRedo, enabled = canRedo) { Icon(LumaIcons.Redo, strings.getString(R.string.redo)) }
            if (compare != null) IconToggleButton(compare, { onCompare() },
                colors = IconButtonDefaults.iconToggleButtonColors(checkedContainerColor = MaterialTheme.colorScheme.secondaryContainer,
                    checkedContentColor = MaterialTheme.colorScheme.onSecondaryContainer)) {
                Icon(LumaIcons.Compare, strings.getString(R.string.compare))
            }
            IconButton(onClick = onProject, enabled = projectEnabled, modifier = Modifier.semantics { if (projectLinked) stateDescription = subtitle }) {
                Icon(LumaIcons.Projects, strings.getString(R.string.save_project),
                    tint = if (projectLinked && projectEnabled) MaterialTheme.colorScheme.primary else LocalContentColor.current)
            }
            FilledTonalButton(onClick = onExport, enabled = exportEnabled, contentPadding = PaddingValues(horizontal = 14.dp),
                modifier = Modifier.padding(start = 2.dp, end = 4.dp)) { Text(strings.getString(R.string.export), maxLines = 1) }
        }
    }
}
