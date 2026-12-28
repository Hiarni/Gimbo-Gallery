package de.luma.gallery.ui

import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import de.luma.gallery.R

// Bausteine der Einstellungen, gleich aufgebaut wie im Gimbo Kalender (CalendarSettings.kt, LightStyle.kt)

@Composable internal fun lightTheme() = MaterialTheme.colorScheme.background.luminance() > .5f

/** Dünner Kartenrand nur im hellen Design: dort heben sich weiße Karten sonst kaum ab. */
@Composable internal fun cardBorder(): BorderStroke? = if (lightTheme()) BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant) else null

/** Kurzer Tick beim Wechsel eines Reiters oder einer Auswahl. */
@Composable internal fun rememberTick(): () -> Unit {
    val haptics = LocalHapticFeedback.current
    // SegmentTick gibt es erst ab Android 14, davor bliebe es stumm
    val type = if (android.os.Build.VERSION.SDK_INT >= 34) HapticFeedbackType.SegmentTick else HapticFeedbackType.TextHandleMove
    return remember(haptics) { { haptics.performHapticFeedback(type) } }
}

/**
 * Mehrere Zeilen bilden zusammen eine Karte: Fläche und Rahmen werden gezeichnet, offene Seiten liegen außerhalb des Ausschnitts.
 * Bewusst keine Surface mit nur teilweise runden Ecken: an ihrer Form prüft Compose auch Tipps, und in den Tests mit Android 10 kamen sie nicht an.
 */
private fun Modifier.groupCard(first: Boolean, last: Boolean, fill: Color, border: BorderStroke?) = drawWithContent {
    val radius = 22.dp.toPx(); val over = radius * 2
    fun area(inset: Float) = (if (first) inset else -over).let { top -> Offset(inset, top) to Size(size.width - inset * 2, size.height - top + (if (last) -inset else over)) }
    clipRect { area(0f).let { (at, extent) -> drawRoundRect(fill, at, extent, CornerRadius(radius)) } }
    drawContent()
    if (border != null) clipRect { val line = border.width.toPx(); area(line / 2).let { (at, extent) -> drawRoundRect(border.brush, at, extent, CornerRadius(radius - line / 2), style = Stroke(line)) } }
}

/** Überschrift eines Themenblocks. */
@Composable
internal fun SettingsTheme(text: String, modifier: Modifier = Modifier) {
    Text(text.uppercase(LocalConfiguration.current.locales[0]), modifier.padding(start = 6.dp, top = 18.dp, bottom = 8.dp).semantics { heading() },
        fontSize = 12.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 1.2.sp, color = MaterialTheme.colorScheme.primary)
}

// Inhalt wird erst beim Aufklappen aufgebaut
@Composable
internal fun SettingsCategory(title: String, open: Boolean, onToggle: () -> Unit, icon: ImageVector, summary: String, first: Boolean = true, last: Boolean = true,
    badge: String? = null, attention: Color? = null, problem: String? = null, content: @Composable () -> Unit) {
    val strings = appStrings()
    val rotation by animateFloatAsState(if (open) 180f else 0f, label = "settingsSection")
    CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.onSurface) {
        Column(Modifier.fillMaxWidth().groupCard(first, last, MaterialTheme.colorScheme.surfaceContainer, cardBorder()).animateContentSize()) {
            if (!first) HorizontalDivider(Modifier.padding(start = 72.dp), color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = .7f))
            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).semantics(mergeDescendants = true) { stateDescription = strings.getString(if (open) R.string.section_expanded else R.string.section_collapsed) }
                .clickable(role = Role.Button, onClick = onToggle).padding(horizontal = 16.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                Box(Modifier.size(40.dp).background(MaterialTheme.colorScheme.primaryContainer, RoundedCornerShape(12.dp)), contentAlignment = Alignment.Center) {
                    Icon(icon, null, Modifier.size(22.dp), tint = MaterialTheme.colorScheme.onPrimaryContainer)
                    if (attention != null) AttentionDot(attention, Modifier.align(Alignment.TopEnd).offset(x = 3.dp, y = (-3).dp), MaterialTheme.colorScheme.surfaceContainer)
                }
                Column(Modifier.weight(1f)) {
                    Text(title, style = MaterialTheme.typography.titleMedium)
                    Text(problem ?: summary, style = MaterialTheme.typography.bodySmall, color = if (problem != null) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
                if (badge != null) Text(badge, Modifier.background(MaterialTheme.colorScheme.tertiary.copy(alpha = .15f), RoundedCornerShape(99.dp)).padding(horizontal = 10.dp, vertical = 4.dp),
                    style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.tertiary, maxLines = 1)
                Icon(LumaIcons.ChevronDown, null, Modifier.size(18.dp).graphicsLayer { rotationZ = rotation }, tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (open) Column(Modifier.fillMaxWidth().padding(start = 18.dp, end = 18.dp, bottom = 18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) { content() }
        }
    }
}

/** Zwischenüberschrift in einer Einstellungsgruppe. */
@Composable
internal fun SettingHead(text: String) { Text(text, Modifier.padding(top = 6.dp).semantics { heading() }, style = MaterialTheme.typography.titleSmall) }

@Composable
internal fun SettingNote(text: String) { Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }

/** Zeile, die etwas öffnet oder startet; extra steht vor dem Pfeil, etwa eine Anzahl. */
@Composable
internal fun SettingRow(label: String, enabled: Boolean = true, note: String? = null, modifier: Modifier = Modifier, action: String? = null, extra: @Composable () -> Unit = {}, onClick: () -> Unit) {
    Row(modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).clickable(enabled = enabled, onClickLabel = action, role = Role.Button, onClick = onClick).heightIn(min = 48.dp).padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Column(Modifier.weight(1f)) {
            Text(label, style = MaterialTheme.typography.bodyLarge, color = if (enabled) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurface.copy(alpha = .38f))
            if (note != null) SettingNote(note)
        }
        extra()
        Icon(LumaIcons.ChevronRight, null, Modifier.size(18.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** Auswahl mit kräftiger Füllung im hellen Design; gewechselt wird mit einem kurzen Tick. */
@Composable
internal fun ChoiceChip(selected: Boolean, enabled: Boolean, onClick: () -> Unit, label: @Composable () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val tick = rememberTick()
    FilterChip(selected, { if (!selected) tick(); onClick() }, label, enabled = enabled,
        colors = if (lightTheme()) FilterChipDefaults.filterChipColors(containerColor = scheme.surfaceContainer, labelColor = scheme.onSurface,
            selectedContainerColor = scheme.primary, selectedLabelColor = scheme.onPrimary) else FilterChipDefaults.filterChipColors())
}
