package de.luma.gallery.ui

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import de.luma.gallery.R
import de.luma.gallery.model.AppSettings

/** Bereiche mit fester Stelle unten im Editor (Zuschneiden, Filter) lassen sich nicht umordnen. */
internal val ORDERED_TOOLS = listOf(R.string.area_adjust to setOf("LIGHT", "COLOR", "DETAILS", "CURVES", "HSL", "MASKS"), R.string.area_markup to setOf("TEXT", "MARKUP", "LAYERS"))

// Reihenfolge der Fotowerkzeuge je Bereich: eine Zeile je Werkzeug mit Pfeilen statt Textknöpfen
@Composable
fun ToolOrderControls(settings: AppSettings, enabled: Boolean, onChange: (AppSettings) -> Unit) {
    val strings = appStrings()
    fun swap(one: String, other: String) = onChange(settings.copy(toolOrder = settings.toolOrder.map { when (it) { one -> other; other -> one; else -> it } }))
    SettingHead(strings.getString(R.string.tool_order))
    ORDERED_TOOLS.forEach { (area, names) ->
        val order = settings.toolOrder.filter { it in names }
        Text(strings.getString(area), Modifier.padding(top = 8.dp), style = MaterialTheme.typography.titleSmall)
        Column {
            order.forEachIndexed { index, name ->
                val page = PhotoToolPage.entries.firstOrNull { it.name == name } ?: return@forEachIndexed
                val label = strings.getString(page.labelRes)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("${index + 1}.", Modifier.width(28.dp), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(label, Modifier.weight(1f))
                    IconButton(onClick = { swap(name, order[index - 1]) }, enabled = enabled && index > 0) { Icon(LumaIcons.ArrowUpward, "${strings.getString(R.string.move_up)}: $label") }
                    IconButton(onClick = { swap(name, order[index + 1]) }, enabled = enabled && index < order.lastIndex) { Icon(LumaIcons.ArrowDownward, "${strings.getString(R.string.move_down)}: $label") }
                }
            }
        }
    }
}
