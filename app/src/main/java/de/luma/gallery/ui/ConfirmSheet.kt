package de.luma.gallery.ui

import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import de.luma.gallery.R
import de.luma.gallery.data.DeletePlan
import de.luma.gallery.model.GalleryMedia

/** Kurze Rückfrage am unteren Rand: Titel, ein Satz und große Knöpfe, die sagen, was passiert. */
@Composable
internal fun ConfirmSheet(title: String, onDismiss: () -> Unit, confirm: String?, onConfirm: () -> Unit, destructive: Boolean, enabled: Boolean = true,
    header: (@Composable () -> Unit)? = null, secondary: (@Composable (Modifier) -> Unit)? = null, content: @Composable ColumnScope.() -> Unit) {
    val strings = appStrings()
    val dismiss by rememberUpdatedState(onDismiss)
    val low = LocalConfiguration.current.let { it.screenHeightDp < 480 && it.screenWidthDp > it.screenHeightDp }
    Dialog(onDismiss, DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        val shown = remember { MutableTransitionState(false).apply { targetState = true } }
        Box(Modifier.fillMaxSize().pointerInput(Unit) { detectTapGestures { dismiss() } }, contentAlignment = Alignment.BottomCenter) {
            AnimatedVisibility(shown, enter = slideInVertically { it / 3 } + fadeIn()) {
                Surface(Modifier.widthIn(max = 560.dp).fillMaxWidth().windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal))
                    .pointerInput(Unit) { detectTapGestures { } }.testTag("confirm_sheet"),
                    shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp), color = MaterialTheme.colorScheme.surfaceContainerHigh) {
                    Column(Modifier.navigationBarsPadding().padding(start = 24.dp, end = 24.dp, top = if (low) 16.dp else 24.dp, bottom = 16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            header?.invoke()
                            Text(title, Modifier.semantics { heading() }, style = MaterialTheme.typography.titleLarge)
                            content()
                        }
                        SheetActions(low) {
                            if (confirm != null) Button(onConfirm, Modifier.heightIn(min = 52.dp), enabled = enabled, colors = if (destructive) ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.error, contentColor = MaterialTheme.colorScheme.onError) else ButtonDefaults.buttonColors()) {
                                Text(confirm, textAlign = TextAlign.Center)
                            }
                            secondary?.invoke(Modifier)
                            OutlinedButton(onDismiss, Modifier.heightIn(min = 52.dp)) { Text(strings.getString(R.string.cancel)) }
                        }
                    }
                }
            }
        }
    }
}

/**
 * Die Knöpfe untereinander, im niedrigen Querformat nebeneinander mit dem wichtigsten rechts. Eine einzige Aufrufstelle für beide Lagen:
 * sonst findet das Ergebnis einer Android-Rückfrage nach dem Drehen seinen Knopf nicht mehr.
 */
@Composable
internal fun SheetActions(sideBySide: Boolean, buttons: @Composable () -> Unit) = Layout(buttons, Modifier.fillMaxWidth()) { measurables, constraints ->
    val gap = 12.dp.roundToPx()
    if (sideBySide) {
        val width = ((constraints.maxWidth - gap * (measurables.size - 1)) / measurables.size).coerceAtLeast(0)
        val height = measurables.maxOf { it.maxIntrinsicHeight(width) }
        val placed = measurables.map { it.measure(Constraints(minWidth = width, maxWidth = width, minHeight = height)) }.asReversed()
        layout(constraints.maxWidth, placed.maxOf { it.height }) { placed.forEachIndexed { index, button -> button.placeRelative(index * (width + gap), 0) } }
    } else {
        val placed = measurables.map { it.measure(Constraints(minWidth = constraints.maxWidth, maxWidth = constraints.maxWidth)) }
        layout(constraints.maxWidth, placed.sumOf { it.height } + gap * (placed.size - 1)) { var y = 0; placed.forEach { it.placeRelative(0, y); y += it.height + gap } }
    }
}

/** Die ersten Bilder als kleine Reihe, der Rest als Zahl. */
@Composable
internal fun MediaPeek(items: List<GalleryMedia>, destructive: Boolean) {
    val context = LocalContext.current
    val shown = if (items.size <= 5) items else items.take(4)
    val size = if (items.size == 1) 96.dp else 52.dp
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        shown.forEach { item ->
            var failed by remember(item.uri) { mutableStateOf(false) }
            Box(Modifier.weight(1f, fill = false).widthIn(max = size).aspectRatio(1f).clip(RoundedCornerShape(12.dp)).background(MaterialTheme.colorScheme.surfaceContainerHighest), contentAlignment = Alignment.Center) {
                if (failed) Icon(if (item.isVideo) LumaIcons.PlayArrow else LumaIcons.PhotoLibrary, null, Modifier.size(22.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                else AsyncImage(coil.request.ImageRequest.Builder(context).data(item.uri).size(if (items.size == 1) 320 else 180).build(), null, Modifier.fillMaxSize(),
                    contentScale = ContentScale.Crop, onError = { failed = true })
            }
        }
        if (items.size > shown.size) Box(Modifier.weight(1f, fill = false).widthIn(max = size).aspectRatio(1f).clip(RoundedCornerShape(12.dp)).background(
            if (destructive) MaterialTheme.colorScheme.errorContainer else MaterialTheme.colorScheme.primaryContainer), contentAlignment = Alignment.Center) {
            Text("+${items.size - shown.size}", style = MaterialTheme.typography.labelLarge,
                color = if (destructive) MaterialTheme.colorScheme.onErrorContainer else MaterialTheme.colorScheme.onPrimaryContainer)
        }
    }
}

@Composable
internal fun SheetText(text: String) = Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)

@Composable
internal fun SheetWarning(text: String) = Surface(shape = RoundedCornerShape(14.dp), color = MaterialTheme.colorScheme.errorContainer, contentColor = MaterialTheme.colorScheme.onErrorContainer) {
    Row(Modifier.fillMaxWidth().padding(12.dp), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(LumaIcons.Info, null, Modifier.size(20.dp)); Text(text, style = MaterialTheme.typography.bodyMedium)
    }
}

// Knopf ohne Innenabstand links, damit er mit dem Text darüber abschließt
@Composable
internal fun SheetLink(text: String, onClick: () -> Unit) =
    TextButton(onClick, Modifier.offset(x = (-12).dp), contentPadding = PaddingValues(horizontal = 12.dp)) { Text(text) }

/**
 * Datei oder Ordner löschen. Was Android in den Papierkorb legen kann, kommt dorthin; alles andere nur mit eigenem Häkchen.
 * plan null: der Inhalt wird noch geprüft. Ohne Papierkorb am Speicherort bleibt nur das endgültige Löschen.
 */
@Composable
internal fun DeleteEntrySheet(name: String, directory: Boolean, plan: DeletePlan?, useTrash: Boolean, onDismiss: () -> Unit,
    onTrash: (others: Boolean) -> Unit, onForever: () -> Unit) {
    val strings = appStrings()
    var forever by remember(plan) { mutableStateOf(false) }
    var others by remember(plan) { mutableStateOf(false) }
    if (plan == null) {
        ConfirmSheet(strings.getString(if (directory) R.string.folder_delete_title else R.string.file_delete_title, name), onDismiss, null, {}, false) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.5.dp); SheetText(strings.getString(R.string.folder_delete_checking))
            }
        }
        return
    }
    val trash = plan.media.isNotEmpty() && useTrash && !forever
    if (trash) ConfirmSheet(strings.getString(if (directory) R.string.folder_delete_title else R.string.file_delete_title, name), onDismiss,
        strings.getString(R.string.move_to_trash), { onTrash(others) }, false, header = { MediaPeek(plan.media, false) }) {
        SheetText(if (directory) strings.getQuantityString(R.plurals.folder_delete_media, plan.media.size, plan.media.size) + " " + strings.getString(R.string.folder_delete_stays)
            else strings.getString(R.string.file_delete_media))
        if (plan.others.isNotEmpty()) Surface(shape = RoundedCornerShape(16.dp), color = MaterialTheme.colorScheme.surfaceContainerHighest) {
            Row(Modifier.fillMaxWidth().toggleable(others, role = Role.Checkbox) { others = it }.padding(start = 4.dp, end = 14.dp, top = 6.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                RoundCheckbox(others, null)
                Column {
                    Text(strings.getQuantityString(R.plurals.folder_delete_others, plan.others.size, plan.others.size), style = MaterialTheme.typography.bodyMedium)
                    Text(strings.getString(R.string.folder_delete_others_hint) + if (plan.unindexed > 0) " " + strings.getQuantityString(R.plurals.folder_delete_unindexed, plan.unindexed, plan.unindexed) else "",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
        if (plan.hidden > 0) SheetWarning(strings.getQuantityString(R.plurals.folder_delete_hidden_stay, plan.hidden, plan.hidden))
        SheetLink(strings.getString(R.string.delete_forever_instead)) { forever = true }
    } else ConfirmSheet(strings.getString(if (directory) R.string.folder_delete_forever_title else R.string.file_delete_forever_title, name), onDismiss,
        strings.getString(R.string.permanently_delete), onForever, true, header = if (plan.media.isEmpty()) null else ({ MediaPeek(plan.media, true) })) {
        val count = plan.media.size + plan.others.size + plan.hidden
        SheetText(listOfNotNull(
            when { !directory || !plan.complete || count == 0 && plan.trashed > 0 -> null; count == 0 -> strings.getString(R.string.folder_delete_empty)
                else -> strings.getQuantityString(R.plurals.folder_delete_forever_hint, count, count) },
            strings.getString(R.string.no_trash_here).takeIf { !plan.trashHere },
            strings.getString(R.string.confirm_delete_hint)).joinToString(" "))
        if (!plan.complete) SheetWarning(strings.getString(R.string.folder_delete_unchecked))
        if (plan.hidden > 0 && useTrash) SheetWarning(strings.getQuantityString(R.plurals.folder_delete_hidden, plan.hidden, plan.hidden))
        if (plan.trashed > 0) SheetWarning(strings.getQuantityString(R.plurals.folder_delete_in_trash, plan.trashed, plan.trashed))
    }
}

/** Ordner aus der Albenansicht: seine Fotos und Videos in den Papierkorb, ohne dass der Ordner erst freigegeben werden muss. */
@Composable
internal fun FolderTrashSheet(name: String, media: List<GalleryMedia>, onDismiss: () -> Unit, onTrash: () -> Unit, onWholeFolder: () -> Unit) {
    val strings = appStrings()
    ConfirmSheet(strings.getString(R.string.folder_delete_title, name), onDismiss, strings.getString(R.string.move_to_trash), onTrash, false, header = { MediaPeek(media, false) }) {
        SheetText(strings.getQuantityString(R.plurals.folder_delete_media, media.size, media.size) + " " + strings.getString(R.string.folder_delete_album_rest))
        SheetLink(strings.getString(R.string.folder_delete_manage), onWholeFolder)
    }
}

/** Einmaliges Angebot nach dem ersten Löschen mit Android-Rückfrage. */
@Composable
internal fun ManageMediaOffer(onAllow: () -> Unit, onLater: () -> Unit, modifier: Modifier = Modifier) {
    val strings = appStrings()
    Surface(modifier.padding(horizontal = 12.dp, vertical = 6.dp).widthIn(max = 560.dp).fillMaxWidth().testTag("manage_offer"), shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh, shadowElevation = 6.dp) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(strings.getString(R.string.manage_offer_title), style = MaterialTheme.typography.titleMedium)
            SheetText(strings.getString(R.string.manage_offer_hint))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onAllow, Modifier.weight(1f)) { Text(strings.getString(R.string.perm_allow)) }
                OutlinedButton(onLater, Modifier.weight(1f)) { Text(strings.getString(R.string.not_now)) }
            }
        }
    }
}
