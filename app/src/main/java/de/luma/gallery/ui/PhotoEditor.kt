package de.luma.gallery.ui

import de.luma.gallery.R
import android.graphics.Bitmap
import kotlinx.coroutines.flow.conflate
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import de.luma.gallery.GalleryViewModel
import de.luma.gallery.data.PhotoEngine
import de.luma.gallery.model.GalleryMedia
import de.luma.gallery.model.History
import de.luma.gallery.model.PhotoRecipe
import de.luma.gallery.model.EditorSession
import de.luma.gallery.model.CropBounds
import de.luma.gallery.model.boundsFor
import de.luma.gallery.model.rotatedClockwise
import de.luma.gallery.model.mirrored
import de.luma.gallery.model.recroppedFrom
import de.luma.gallery.model.withText
import de.luma.gallery.model.withMarkup
import de.luma.gallery.model.PhotoMarkup
import de.luma.gallery.model.MarkupKind
import de.luma.gallery.model.PHOTO_MARKUP_LIMIT
import java.util.UUID
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive

internal class HistoryStore<T> {
    private var token: String? = null
    private var saved: History<T>? = null
    @Synchronized fun restore(token: String, present: T): History<T> = saved?.takeIf { this.token == token && it.present == present } ?: History(present = present)
    @Synchronized fun save(token: String, history: History<T>) { this.token = token; saved = history }
}

internal val PhotoHistoryStore = HistoryStore<PhotoRecipe>()

/** Die vier festen Bereiche des Fotoeditors. */
internal enum class PhotoArea(val labelRes: Int, val icon: androidx.compose.ui.graphics.vector.ImageVector) {
    CROP(R.string.area_crop, LumaIcons.Crop), ADJUST(R.string.area_adjust, LumaIcons.Tune), FILTERS(R.string.filters, LumaIcons.AutoAwesome), MARKUP(R.string.area_markup, LumaIcons.Brush)
}

// Seiten mit mehr als einem Regler: ihr Bedienfeld lässt sich hochziehen
private val LONG_PAGES = setOf(PhotoToolPage.CURVES, PhotoToolPage.HSL, PhotoToolPage.MASKS, PhotoToolPage.LAYERS, PhotoToolPage.TEXT, PhotoToolPage.MARKUP)

internal enum class CropTool { ASPECT, PERSPECTIVE_X, PERSPECTIVE_Y, PRECISE }

/** Bild gedrückt halten zeigt das Original. Kurzes Tippen bleibt ohne Wirkung, damit nichts aufblitzt. */
private fun Modifier.holdForOriginal(onHold: (Boolean) -> Unit) = pointerInput(Unit) {
    awaitEachGesture {
        awaitFirstDown()
        if (withTimeoutOrNull(180) { waitForUpOrCancellation(); true } == null) {
            onHold(true)
            try { waitForUpOrCancellation() } finally { onHold(false) }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PhotoEditor(item: GalleryMedia, vm: GalleryViewModel, session: EditorSession, onBack: () -> Unit) {
    val strings = appStrings()
    val context = LocalContext.current
    val appState by vm.state.collectAsStateWithLifecycle()
    var history by remember(session.token) { mutableStateOf(PhotoHistoryStore.restore(session.token, session.photo ?: PhotoRecipe())) }
    var draft by remember(history.present) { mutableStateOf(history.present) }
    val order = appState.settings.toolOrder
    var area by rememberSaveable(item.id) { mutableStateOf(PhotoArea.ADJUST) }
    // Ohne eigene Wahl steht das erste Werkzeug der eingestellten Reihenfolge da
    var chosenTool by rememberSaveable(item.id) { mutableStateOf<AdjustTool?>(null) }
    val adjustTools = remember(order) { AdjustTool.entries.sortedBy { order.indexOf(it.page.name) } }
    val adjustTool = chosenTool ?: adjustTools.first()
    var cropTool by rememberSaveable(item.id) { mutableStateOf(CropTool.ASPECT) }
    var markupPage by rememberSaveable(item.id) { mutableStateOf(PhotoToolPage.MARKUP) }
    val tab = when (area) { PhotoArea.CROP -> PhotoToolPage.CROP; PhotoArea.ADJUST -> adjustTool.page; PhotoArea.FILTERS -> PhotoToolPage.FILTERS; PhotoArea.MARKUP -> markupPage }
    var holding by remember { mutableStateOf(false) }
    var original by rememberSaveable(item.id) { mutableStateOf(false) }
    var exportDialog by rememberSaveable(session.token) { mutableStateOf(false) }
    var projectDialog by rememberSaveable { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var selectedMaskId by rememberSaveable(session.token) { mutableStateOf<String?>(null) }
    var selectedTextId by rememberSaveable(session.token) { mutableStateOf<String?>(null) }
    var selectedMarkupId by rememberSaveable(session.token) { mutableStateOf<String?>(null) }
    var markupTool by rememberSaveable(session.token) { mutableStateOf(MarkupKind.BRUSH) }
    val selectedMarkup = draft.markups.find { it.id == selectedMarkupId }
    val selectedText = draft.texts.find { it.id == selectedTextId } ?: draft.texts.firstOrNull()
    val source by produceState<Bitmap?>(null, item.id) {
        var generated: Bitmap? = null
        try { value = withContext(Dispatchers.IO) { PhotoEngine.decode(context, item.uri, 1280).also { generated = it } } }
        catch (failure: Exception) {
            generated?.recycle()
            if (failure is CancellationException) throw failure
            error = strings.getString(R.string.image_open_failed)
        }
        catch(failure:OutOfMemoryError) {generated?.recycle();error=strings.getString(R.string.image_memory_limit)}
    }
    val previewRecipe = if (tab == PhotoToolPage.CROP) draft.copy(cropRatio = null, cropBounds = null, texts = emptyList(), markups = emptyList(), masks = emptyList()) else draft
    var edited by remember(source) {mutableStateOf<Bitmap?>(null)}
    val liveRecipe by rememberUpdatedState(previewRecipe)
    LaunchedEffect(source) {
        val loaded=source ?: return@LaunchedEffect
        snapshotFlow {liveRecipe}.conflate().collect {current->
            var generated:Bitmap?=null
            try {
                edited=withContext(Dispatchers.Default) {
                    val renderContext=currentCoroutineContext()
                    PhotoEngine.render(loaded,current) {renderContext.ensureActive()}.also {generated=it}
                }
                error=null
            } catch(failure:Exception) {
                generated?.recycle()
                if(failure is CancellationException) throw failure
                error=strings.getString(R.string.image_edit_failed)
            }
            catch(failure:OutOfMemoryError) {generated?.recycle();error=strings.getString(R.string.image_memory_limit)}
        }
    }
    val enteredProjectId = remember(session.token) { session.projectId }
    LaunchedEffect(session.projectId) { if (session.projectId != null && session.projectId != enteredProjectId) vm.photoDraft(session, history.present) }
    val accept: (History<PhotoRecipe>) -> Unit = {
        val changed = it.present != history.present
        history = it
        PhotoHistoryStore.save(session.token, it)
        if (changed) vm.photoDraft(session, it.present)
    }
    val commit: (PhotoRecipe) -> Unit = { accept(history.commit(it)) }
    val createMarkup: (PhotoMarkup) -> Unit = { mark ->
        if (draft.markups.size < PHOTO_MARKUP_LIMIT) {
            commit(draft.copy(markups = draft.markups + mark))

            selectedMarkupId = if (mark.kind == MarkupKind.BRUSH) null else mark.id
        }
    }
    val project = appState.projects.find { it.id == session.projectId }
    val imageAspect = source?.let { if (draft.quarterTurns.mod(2) == 0) it.width.toFloat() / it.height else it.height.toFloat() / it.width } ?: 1f
    val bounds = draft.boundsFor(imageAspect)
    val commitCrop: (PhotoRecipe) -> Unit = { commit(it.recroppedFrom(history.present, imageAspect)) }
    val previewContent: @Composable (Modifier) -> Unit = { modifier ->
        Box(modifier.padding(horizontal = 4.dp).clip(RoundedCornerShape(16.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerLowest), contentAlignment = Alignment.Center) {
            val showOriginal = original || holding
            val preview = if (showOriginal) source else edited
            if (preview != null && tab == PhotoToolPage.CROP && !original && !appState.exporting) Box(Modifier.padding(12.dp)) { CropPreview(preview, bounds, draft.cropRatio != null,
                // Mit Rand, damit die Ziehpunkte an den Bildecken ganz zu sehen und zu greifen sind
                onChange = { draft = draft.copy(cropBounds = it) }, onFinish = { commitCrop(draft) }) }
            else if (preview != null && tab == PhotoToolPage.MASKS && !original && !appState.exporting) PhotoMaskPreview(preview,
                draft.masks.find { it.id == selectedMaskId } ?: draft.masks.firstOrNull(),
                onChange = { mask -> draft = draft.copy(masks = draft.masks.map { if (it.id == mask.id) mask else it }) }, onFinish = { commit(draft) })
            else if (preview != null && tab == PhotoToolPage.TEXT && !original && !appState.exporting) PhotoTextPreview(preview, selectedText,
                onChange = { draft = draft.withText(it) }, onFinish = { commit(draft) })
            else if (preview != null && tab == PhotoToolPage.MARKUP && !original && !appState.exporting) PhotoMarkupPreview(preview,
                selectedMarkup, markupTool, draft.markups.lastOrNull { it.kind == markupTool }, draft.markups.size < PHOTO_MARKUP_LIMIT,
                onChange = { draft = draft.withMarkup(it) }, onFinish = { commit(draft) }, onCreate = createMarkup)
            else if (preview != null) Image(preview.asImageBitmap(), if (showOriginal) strings.getString(R.string.original) else strings.getString(R.string.edit_preview), Modifier.fillMaxSize().holdForOriginal { holding = it }, contentScale = ContentScale.Fit)
            else if (error == null) CircularProgressIndicator()
            if (showOriginal && preview != null) Surface(Modifier.align(Alignment.TopCenter).padding(top = 8.dp).clearAndSetSemantics { }, shape = RoundedCornerShape(50),
                color = MaterialTheme.colorScheme.inverseSurface.copy(alpha = .85f), contentColor = MaterialTheme.colorScheme.inverseOnSurface) {
                Text(strings.getString(R.string.original), Modifier.padding(horizontal = 14.dp, vertical = 6.dp), style = MaterialTheme.typography.labelLarge, maxLines = 1)
            }
            error?.let { Text(it, Modifier.padding(24.dp)) }
        }
    }
    // Bis die Vorschau geladen ist, fehlt das echte Seitenverhältnis des Bildes (imageAspect wäre 1)
    val aspectKnown = source != null
    val markupFull = draft.markups.size >= PHOTO_MARKUP_LIMIT
    val tools = when (area) {
        PhotoArea.CROP -> listOf(
            EditorTool(LumaIcons.Aspect, strings.getString(R.string.tool_aspect), cropTool == CropTool.ASPECT, draft.cropRatio != null || bounds != CropBounds()) { cropTool = CropTool.ASPECT },
            EditorTool(LumaIcons.Rotate90DegreesCw, strings.getString(R.string.tool_rotate), enabled = aspectKnown) { commit(draft.rotatedClockwise()) },
            EditorTool(LumaIcons.Flip, strings.getString(R.string.mirror)) { commit(draft.mirrored()) },
            EditorTool(LumaIcons.PerspectiveX, strings.getString(R.string.tool_perspective_x), cropTool == CropTool.PERSPECTIVE_X, draft.perspectiveX != 0f) { cropTool = CropTool.PERSPECTIVE_X },
            EditorTool(LumaIcons.PerspectiveY, strings.getString(R.string.tool_perspective_y), cropTool == CropTool.PERSPECTIVE_Y, draft.perspectiveY != 0f) { cropTool = CropTool.PERSPECTIVE_Y },
            EditorTool(LumaIcons.Tune, strings.getString(R.string.tool_precise), cropTool == CropTool.PRECISE) { cropTool = CropTool.PRECISE })
        PhotoArea.ADJUST -> adjustTools.map { tool -> EditorTool(tool.icon, strings.getString(tool.label), tool == adjustTool, tool.changed(draft)) { chosenTool = tool } }
        PhotoArea.FILTERS -> emptyList()
        PhotoArea.MARKUP -> order.flatMap { name -> when (name) {
            "TEXT" -> listOf(EditorTool(LumaIcons.Text, strings.getString(R.string.text), markupPage == PhotoToolPage.TEXT, draft.texts.isNotEmpty()) { markupPage = PhotoToolPage.TEXT })
            "LAYERS" -> listOf(EditorTool(LumaIcons.Layers, strings.getString(R.string.layers), markupPage == PhotoToolPage.LAYERS) { markupPage = PhotoToolPage.LAYERS })
            "MARKUP" -> markupTools.map { (kind, icon) -> EditorTool(icon, strings.getString(kind.labelRes), markupPage == PhotoToolPage.MARKUP && (selectedMarkup?.kind ?: markupTool) == kind,
                draft.markups.any { it.kind == kind }, !markupFull || draft.markups.any { it.kind == kind }) { markupPage = PhotoToolPage.MARKUP; markupTool = kind; selectedMarkupId = null } }
            else -> emptyList()
        } }
    }
    val controlsContent: @Composable (Modifier) -> Unit = { modifier ->
        if (appState.exporting) ExportStatus(onCancel = vm::cancelExport, snapshot = appState.exportSnapshot)
        else EditorAreas(modifier, PhotoArea.entries, area, strings.getString(R.string.photo_tools), { it.icon }, { strings.getString(it.labelRes) }, { area = it }) { inner -> Column(inner) {
            if (tools.isNotEmpty()) key(area) { EditorToolRow(tools) }
            key(tab, if (tab == PhotoToolPage.CROP) cropTool else null) { Column(Modifier.weight(1f, fill = false).fillMaxWidth().verticalScroll(rememberScrollState()).padding(start = 16.dp, end = 16.dp, bottom = 8.dp)) {
                when (tab) {
                    PhotoToolPage.LIGHT, PhotoToolPage.COLOR, PhotoToolPage.DETAILS ->
                        key(adjustTool) { PhotoAdjustmentControls(adjustTool, draft, { draft = it }, { commit(draft) }, commit) }
                    PhotoToolPage.HSL -> PhotoHslControls(draft, { draft = it }, { commit(draft) })
                    PhotoToolPage.MASKS -> PhotoMaskControls(draft, { draft = it }, { commit(draft) }, commit, selectedMaskId, { selectedMaskId = it })
                    PhotoToolPage.LAYERS -> PhotoLayersControls(draft, { draft = it }, { commit(draft) }, commit)
                    PhotoToolPage.CURVES -> PhotoCurvesControls(draft.curves, { draft = draft.copy(curves = it) },
                        { commit(draft) }, { commit(draft.copy(curves = it)) })
                    PhotoToolPage.TEXT -> PhotoTextControls(draft.texts, selectedText, { selectedTextId = it },
                        { draft = draft.withText(it) }, { commit(draft) }, { commit(draft.copy(texts = it)) })
                    PhotoToolPage.MARKUP -> PhotoMarkupControls(draft.markups, selectedMarkup, { id -> selectedMarkupId = id; draft.markups.find { it.id == id }?.let { markupTool = it.kind } },
                        { val mark = draft.markups.lastOrNull { it.kind == markupTool }?.next(UUID.randomUUID().toString(),
                            listOf(de.luma.gallery.model.MarkupPoint(.3f, .3f), de.luma.gallery.model.MarkupPoint(.7f, .7f)))
                            ?: PhotoMarkup(UUID.randomUUID().toString(), markupTool, color = if (markupTool == MarkupKind.COVER) 0xFF000000L else 0xFFFF5252L)
                            createMarkup(mark); selectedMarkupId = mark.id },
                        { draft = draft.withMarkup(it) }, { commit(draft) }, { commit(draft.copy(markups = it)) })
                    PhotoToolPage.CROP -> {
                        when (cropTool) {
                            CropTool.ASPECT -> {
                                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    items(listOf(strings.getString(R.string.free_crop) to null, "1:1" to 1f, "4:3" to 4f/3, "3:4" to 3f/4, "16:9" to 16f/9, "9:16" to 9f/16)) { (label, ratio) ->
                                        FilterChip(draft.cropRatio == ratio, { commitCrop(draft.copy(cropRatio = ratio,
                                            cropBounds = if (ratio == null) bounds else CropBounds.centered(imageAspect, ratio))) }, { Text(label) }, enabled = aspectKnown)
                                    }
                                }
                                FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalArrangement = Arrangement.Center, itemVerticalAlignment = Alignment.CenterVertically) {
                                    Text(strings.getString(R.string.crop_drag_hint), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    TextButton(onClick = { commitCrop(draft.copy(cropBounds = CropBounds.centered(imageAspect, draft.cropRatio))) }, enabled = aspectKnown) { Text(strings.getString(R.string.reset_crop)) }
                                }
                            }
                            CropTool.PERSPECTIVE_X -> SingleSlider(strings.getString(R.string.perspective_horizontal), draft.perspectiveX, -.4f.. .4f, { draft = draft.copy(perspectiveX = it) }, { commit(draft) },
                                onReset = { commit(draft.copy(perspectiveX = 0f)) })
                            CropTool.PERSPECTIVE_Y -> SingleSlider(strings.getString(R.string.perspective_vertical), draft.perspectiveY, -.4f.. .4f, { draft = draft.copy(perspectiveY = it) }, { commit(draft) },
                                onReset = { commit(draft.copy(perspectiveY = 0f)) })
                            CropTool.PRECISE -> if (aspectKnown) {
                                val maximum = CropBounds.centered(imageAspect, draft.cropRatio)
                                EditorSlider(if (draft.cropRatio == null) strings.getString(R.string.width) else strings.getString(R.string.size), (bounds.width / maximum.width).coerceIn(.05f, 1f), .05f..1f,
                                    onChange = { draft = draft.copy(cropBounds = bounds.withSize(maximum.width * it,
                                        if (draft.cropRatio == null) bounds.height else maximum.height * it)) }, onFinish = { commitCrop(draft) })
                                if (draft.cropRatio == null) EditorSlider(strings.getString(R.string.height), bounds.height, .05f..1f,
                                    onChange = { draft = draft.copy(cropBounds = bounds.withSize(bounds.width, it)) }, onFinish = { commitCrop(draft) })
                                EditorSlider(strings.getString(R.string.horizontal_position), if (bounds.width >= 1) 0f else bounds.left / (1 - bounds.width), 0f..1f,
                                    onChange = { draft = draft.copy(cropBounds = bounds.move(it * (1 - bounds.width) - bounds.left, 0f)) }, onFinish = { commitCrop(draft) })
                                EditorSlider(strings.getString(R.string.vertical_position), if (bounds.height >= 1) 0f else bounds.top / (1 - bounds.height), 0f..1f,
                                    onChange = { draft = draft.copy(cropBounds = bounds.move(0f, it * (1 - bounds.height) - bounds.top)) }, onFinish = { commitCrop(draft) })
                            }
                        }
                        val overlays = draft.markups.isNotEmpty() || draft.masks.isNotEmpty()
                        if (cropTool == CropTool.PERSPECTIVE_X || cropTool == CropTool.PERSPECTIVE_Y) {
                            if ((overlays || draft.texts.isNotEmpty()) && (draft.perspectiveX != 0f || draft.perspectiveY != 0f))
                                Text(strings.getString(R.string.perspective_overlays_hint), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                            else Text(strings.getString(R.string.perspective_hint), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        } else if (overlays) Text(strings.getString(R.string.crop_overlays_hint), style = MaterialTheme.typography.bodySmall)
                        else if (draft.texts.isNotEmpty()) Text(strings.getString(R.string.crop_text_hint), style = MaterialTheme.typography.bodySmall)
                    }
                    PhotoToolPage.FILTERS -> { Spacer(Modifier.height(12.dp)); PhotoFilters(source, draft, { draft = it }, { commit(draft) }, commit) }
                }
            } }
        } }
    }
    Column(Modifier.fillMaxSize().safeDrawingPadding()) {
        EditorTopBar(strings.getString(R.string.edit_photo),
            project?.name?.let { strings.getString(R.string.autosave_project, it) } ?: strings.getString(R.string.original_preserved), onBack,
            canUndo = history.past.isNotEmpty() && !appState.exporting, canRedo = history.future.isNotEmpty() && !appState.exporting,
            onUndo = { accept(history.undo()) }, onRedo = { accept(history.redo()) },
            compare = original, onCompare = { original = !original },
            projectLinked = project != null, projectEnabled = source != null && !appState.exporting && !appState.savingProject,
            onProject = { commit(draft); projectDialog = true },
            resetEnabled = draft != PhotoRecipe() && !appState.exporting, onReset = { commit(PhotoRecipe()) },
            saveEnabled = source != null && edited != null && appState.settingsReady && !appState.exporting, onSave = { exportDialog = true })
        appState.settingsError?.let { message -> Row(Modifier.padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(message, Modifier.weight(1f), style = MaterialTheme.typography.bodySmall)
            TextButton(onClick = vm::reloadSettings) { Text(strings.getString(R.string.retry_settings)) }
        } }
        EditorPanes(Modifier.weight(1f), previewContent, controlsContent,
            resizable = !appState.exporting && (tab in LONG_PAGES || tab == PhotoToolPage.CROP && cropTool == CropTool.PRECISE))
    }
    if (exportDialog) PhotoExportDialog(appState.exportOptions, needsMediaLocation = item.uri.authority == "media", onDismiss = { exportDialog = false },
        onExport = { options -> commit(draft); exportDialog = false; vm.exportPhoto(item, draft, options) },
        overwriteItem=item,onOverwrite={chosen,options->commit(draft);exportDialog=false;vm.overwritePhoto(item,draft,options,chosen.quality)})
    if (projectDialog) SaveProjectDialog(project?.name ?: item.name.substringBeforeLast('.'), session.projectId != null,
        onDismiss = { projectDialog = false }, onSave = { name, copy -> vm.saveProject(name, copy, photo = draft); projectDialog = false })
}

@Composable
fun ExportStatus(onCancel: () -> Unit, snapshot: de.luma.gallery.data.ExportSnapshot? = null) {
    val strings = appStrings()
    Column(Modifier.fillMaxWidth().padding(24.dp)) {
        if (snapshot?.percent != null) LinearProgressIndicator(progress = { snapshot.percent / 100f }, modifier = Modifier.fillMaxWidth())
        else LinearProgressIndicator(Modifier.fillMaxWidth())
        snapshot?.let { Text(strings.getString(R.string.export_count, it.completed, it.total)) }
        Spacer(Modifier.height(12.dp))
        Text(strings.getString(if (snapshot?.overwriting == true) R.string.replacing_original else R.string.saving_copy), style = MaterialTheme.typography.bodySmall)
        TextButton(onClick = onCancel) { Text(strings.getString(R.string.cancel)) }
    }
}
