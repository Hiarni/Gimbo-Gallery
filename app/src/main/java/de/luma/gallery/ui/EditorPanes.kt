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
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import de.luma.gallery.R

/** Wie das Bedienfeld gerade liegt: unter dem Bild, daneben am Handy quer (wenig Höhe) oder daneben am Tablet. */
internal enum class EditorLayout { PORTRAIT, LOW, LARGE }
internal val LocalEditorLayout = staticCompositionLocalOf { EditorLayout.PORTRAIT }

/** [resizable]: für lange Werkzeugseiten lässt sich das Bedienfeld hochziehen; sonst ist es nur so hoch wie sein Inhalt und das Bild bekommt den Rest. */
@Composable
fun EditorPanes(modifier: Modifier, preview: @Composable (Modifier) -> Unit, controls: @Composable (Modifier) -> Unit, resizable: Boolean = true) {
    val strings = appStrings()
    var dragged by rememberSaveable { mutableStateOf<Float?>(null) }
    val density = LocalDensity.current
    BoxWithConstraints(modifier.fillMaxWidth()) {
        val windowWidth = maxWidth
        val windowHeight = maxHeight
        val wide = maxWidth >= 840.dp || maxWidth > maxHeight * 1.5f
        // Querformat: Vorschau links, Bedienfeld rechts auf der Daumenseite
        val panelWidth = (windowWidth*.46f).coerceIn(minOf(320.dp,windowWidth*.5f),440.dp)
        val heightPx = with(density) { windowHeight.toPx() }.coerceAtLeast(1f)
        // Auf kleinen Handys reicht die Hälfte nicht für Werkzeugreihe, Bereiche und Inhalt: dann mehr, solange vom Bild genug bleibt
        val normal = (minOf(310.dp, windowHeight-130.dp)/windowHeight).coerceIn(.5f, .78f)
        val fraction = dragged ?: normal
        val minimum = minOf(150.dp, (windowHeight-80.dp).coerceAtLeast(0.dp))
        val panelHeight = (windowHeight*(if (resizable) fraction else .7f)).coerceIn(minimum,windowHeight)
        CompositionLocalProvider(LocalEditorLayout provides if (!wide) EditorLayout.PORTRAIT else if (windowHeight < 560.dp) EditorLayout.LOW else EditorLayout.LARGE) {
            // Vorschau und Bedienfeld haben für beide Lagen nur eine Aufrufstelle: gespeicherter Zustand und Dateiauswahl hängen an ihr
            // und gingen beim Drehen sonst verloren (offener Dialog, getippter Text, gewählte Datei)
            Layout({
                Box { preview(Modifier.fillMaxSize()) }
                Surface((if (wide) Modifier else Modifier.snackbarClearance()).testTag("editor_controls"),
                    shape=RoundedCornerShape(20.dp),color=MaterialTheme.colorScheme.surfaceContainer) {
                    Column {
                        if (!wide && resizable) Box(Modifier.fillMaxWidth().height(20.dp)
                            .semantics {
                                contentDescription=strings.getString(R.string.editor_panel)
                                customActions=listOf(
                                    CustomAccessibilityAction(strings.getString(R.string.expand_tools)) {dragged=.78f;true},
                                    CustomAccessibilityAction(strings.getString(R.string.collapse_tools)) {dragged=.36f;true})
                            }
                            .draggable(rememberDraggableState {delta->dragged=((dragged ?: normal)-delta/heightPx).coerceIn(.3f,.8f)},Orientation.Vertical)
                            .clickable {dragged=if(fraction<.76f) .78f else normal.coerceAtMost(.6f)},contentAlignment=Alignment.Center) {
                            Box(Modifier.width(36.dp).height(4.dp).background(MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha=.4f),RoundedCornerShape(50)))
                        }
                        controls(Modifier.weight(1f,fill=wide).fillMaxWidth())
                    }
                }
            }) { (picture, panel), constraints ->
                val gap = 8.dp.roundToPx(); val width = constraints.maxWidth; val height = constraints.maxHeight
                if (wide) {
                    val side = panel.measure(Constraints.fixed(panelWidth.roundToPx(), (height - gap).coerceAtLeast(0)))
                    val main = picture.measure(Constraints.fixed((width - side.width - gap).coerceAtLeast(0), (height - gap).coerceAtLeast(0)))
                    layout(width, height) { main.placeRelative(0, 0); side.placeRelative(main.width, 0) }
                } else {
                    val inner = (width - 2 * gap).coerceAtLeast(0)
                    val below = panel.measure(Constraints(minWidth = inner, maxWidth = inner, maxHeight = panelHeight.roundToPx().coerceAtMost((height - gap).coerceAtLeast(0))))
                    val main = picture.measure(Constraints.fixed(width, (height - below.height - gap).coerceAtLeast(0)))
                    layout(width, height) { main.placeRelative(0, 0); below.placeRelative(gap, main.height) }
                }
            }
        }
    }
}

// Gemeinsame Kopfzeile von Foto- und Videoeditor: Schließen, Verlauf, Vergleich und Speichern stehen immer an derselben Stelle, Seltenes im Punktemenü
@Composable
internal fun EditorTopBar(title: String, subtitle: String, onBack: () -> Unit,
    canUndo: Boolean, canRedo: Boolean, onUndo: () -> Unit, onRedo: () -> Unit,
    compare: Boolean? = null, onCompare: () -> Unit = {},
    projectLinked: Boolean, projectEnabled: Boolean, onProject: () -> Unit,
    resetEnabled: Boolean = false, onReset: (() -> Unit)? = null,
    saveEnabled: Boolean, onSave: () -> Unit) {
    val strings = appStrings()
    val large = LocalDensity.current.fontScale
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        // Auf schmalen Handys hat der Titel neben den Knöpfen keinen Platz; die Ansicht nennt ihn dann nur der Bildschirmleser
        val showTitle = maxWidth >= 480.dp
        // Bei sehr großer Schrift braucht „Speichern“ den Platz des Vergleichs, der dann im Menü steht
        val compareInMenu = compare != null && maxWidth < (278 + 66 * large).dp
        Row(Modifier.fillMaxWidth().heightIn(min=56.dp).padding(horizontal=2.dp).semantics { paneTitle = title },
            verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) { Icon(LumaIcons.Close, strings.getString(R.string.close)) }
            if (showTitle) Column(Modifier.weight(1f).padding(horizontal=4.dp)) {
                Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(subtitle, style = MaterialTheme.typography.labelSmall, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            } else Spacer(Modifier.weight(1f))
            IconButton(onClick = onUndo, enabled = canUndo) { Icon(LumaIcons.Undo, strings.getString(R.string.undo)) }
            IconButton(onClick = onRedo, enabled = canRedo) { Icon(LumaIcons.Redo, strings.getString(R.string.redo)) }
            if (compare != null && !compareInMenu) IconToggleButton(compare, { onCompare() },
                colors = IconButtonDefaults.iconToggleButtonColors(checkedContainerColor = MaterialTheme.colorScheme.secondaryContainer,
                    checkedContentColor = MaterialTheme.colorScheme.onSecondaryContainer)) {
                Icon(LumaIcons.Compare, strings.getString(R.string.compare))
            }
            var menu by remember { mutableStateOf(false) }
            Box {
                IconButton(onClick = { menu = true }) { Icon(LumaIcons.More, strings.getString(R.string.more_actions)) }
                DropdownMenu(menu, { menu = false }) {
                    if (compareInMenu) DropdownMenuItem({ Text(strings.getString(R.string.compare)) }, { menu = false; onCompare() }, leadingIcon = { Icon(LumaIcons.Compare, null) },
                        trailingIcon = { if (compare == true) Icon(LumaIcons.Check, null) })
                    DropdownMenuItem({ Column {
                        Text(strings.getString(R.string.save_project))
                        if (projectLinked) Text(subtitle, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    } }, { menu = false; onProject() }, enabled = projectEnabled, leadingIcon = { Icon(LumaIcons.Projects, null) })
                    if (onReset != null) DropdownMenuItem({ Text(strings.getString(R.string.reset_all)) }, { menu = false; onReset() }, enabled = resetEnabled, leadingIcon = { Icon(LumaIcons.Refresh, null) })
                }
            }
            Button(onClick = onSave, enabled = saveEnabled, contentPadding = PaddingValues(horizontal = 14.dp),
                modifier = Modifier.padding(start = 2.dp, end = 6.dp)) { FitText(strings.getString(R.string.save), MaterialTheme.typography.labelLarge) }
        }
    }
}
