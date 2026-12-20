package de.luma.gallery.ui

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import de.luma.gallery.R
import de.luma.gallery.model.AppSettings

// Reihenfolge der Fotowerkzeuge: eine Zeile je Werkzeug mit Pfeilen statt Textknöpfen
@Composable
fun ToolOrderControls(settings: AppSettings, enabled: Boolean, onChange: (AppSettings) -> Unit) {
    val strings = appStrings()
    fun move(index: Int, by: Int) = onChange(settings.copy(toolOrder = settings.toolOrder.toMutableList().also { java.util.Collections.swap(it, index, index + by) }))
    Text(strings.getString(R.string.tool_order), style = MaterialTheme.typography.titleSmall)
    Column {
        settings.toolOrder.forEachIndexed { index, name ->
            val page = PhotoToolPage.entries.firstOrNull { it.name == name } ?: return@forEachIndexed
            val label = strings.getString(page.labelRes)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("${index + 1}.", Modifier.width(28.dp), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(label, Modifier.weight(1f))
                IconButton(onClick = { move(index, -1) }, enabled = enabled && index > 0) { Icon(LumaIcons.ArrowUpward, "${strings.getString(R.string.move_up)}: $label") }
                IconButton(onClick = { move(index, 1) }, enabled = enabled && index < settings.toolOrder.lastIndex) { Icon(LumaIcons.ArrowDownward, "${strings.getString(R.string.move_down)}: $label") }
            }
        }
    }
}
