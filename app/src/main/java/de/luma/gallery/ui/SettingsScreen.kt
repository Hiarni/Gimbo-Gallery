package de.luma.gallery.ui

import de.luma.gallery.R
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.selection.toggleable
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.ui.unit.sp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import de.luma.gallery.GalleryState
import de.luma.gallery.Updater
import de.luma.gallery.model.*
import de.luma.gallery.localization.AppLanguage
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.text.Normalizer
import java.util.Locale

/** Von einer Hinweis-Benachrichtigung angefragter Bereich, der beim Öffnen aufgeklappt wird. */
internal val settingsRequest = mutableStateOf<String?>(null)

private class SettingItem(val labels: List<Int>, val content: @Composable () -> Unit)
private class SettingSection(val key: String, val theme: Int, val title: Int, val summary: Int, val icon: ImageVector, val items: List<SettingItem>)

/** Angezeigte Texte eines Bereichs: Kopf (Titel und Beschreibung) und je Option ihre Texte. */
internal class SearchableSection(val key: String, val head: String, val items: List<String>)

/** Klein, ohne Akzente und ß, damit „grosse“ auch „Größe“ findet. */
internal fun normalizeSearch(text: String): String =
    Normalizer.normalize(text.lowercase(Locale.ROOT), Normalizer.Form.NFD).replace(Regex("\\p{Mn}+"), "").replace("ß", "ss").replace("ae", "a").replace("oe", "o").replace("ue", "u")

/** Jedes Wort muss im Bereich vorkommen; null = ganzer Bereich (Treffer im Kopf), sonst die Optionen mit mindestens einem Wort. */
internal fun searchSettings(query: String, sections: List<SearchableSection>): Map<String, Set<Int>?> {
    val words = normalizeSearch(query).split(' ').filter { it.isNotBlank() }
    if (words.isEmpty()) return sections.associate { it.key to null }
    val out = LinkedHashMap<String, Set<Int>?>()
    sections.forEach { section ->
        val head = normalizeSearch(section.head)
        val items = section.items.map(::normalizeSearch)
        if (!words.all { word -> word in head || items.any { word in it } }) return@forEach
        out[section.key] = if (words.all { it in head }) null else items.indices.filter { i -> words.any { it in items[i] } }.toSet()
    }
    return out
}

@Composable
fun SettingsScreen(state: GalleryState, onBack: () -> Unit, onSettings: (AppSettings) -> Unit,
    onImport: () -> Unit, onTrash: () -> Unit,
    language: AppLanguage = AppLanguage.current(), onLanguage: (AppLanguage) -> Unit = { it.select() }, onRetrySettings: () -> Unit = {}, onFiles: () -> Unit = {}, onSaveBackup: () -> Unit = {}, onReadBackup: () -> Unit = {},
    onSaveArchive: () -> Unit = {}, onReadArchive: () -> Unit = {}, onCancelBackup: () -> Unit = {}, onPermissions: () -> Unit = {},
    sortChoice: AppSettings? = null, onSort: (AppSettings) -> Unit = onSettings) {
    val strings = appStrings()
    var sorting by remember { mutableStateOf(false) }
    var query by rememberSaveable { mutableStateOf("") }
    // Beim Öffnen alles zugeklappt, danach höchstens eine Gruppe offen; während der Suche sind Treffer offen, bis man sie selbst zuklappt
    var opened by rememberSaveable { mutableStateOf<String?>(null) }
    var closedInSearch by remember(query) { mutableStateOf(setOf<String>()) }
    val updateWaiting = Updater.infoOf(Updater.state) != null
    val problems = de.luma.gallery.Notices.problems
    // Nur beim Öffnen festlegen, damit nichts springt, während man im Bereich ist: Probleme, dann ein wartendes Update
    val urgent = remember { problems.toList() + listOfNotNull("update".takeIf { updateWaiting }) }
    val list = androidx.compose.foundation.lazy.rememberLazyListState()
    val scope = rememberCoroutineScope()
    val requested by settingsRequest
    if (sorting) MediaSortDialog(sortChoice ?: state.settings, { sorting = false }, onSort)

    val sections = buildSections(state, onSettings, language, onLanguage, onImport, onTrash, onFiles, onSaveBackup, onReadBackup, onSaveArchive, onReadArchive, onCancelBackup, onPermissions) { sorting = true }
        .map { section -> if (section.key in urgent) SettingSection(section.key, R.string.settings3_urgent, section.title, section.summary, section.icon, section.items) else section }
        .sortedBy { section -> urgent.indexOf(section.key).let { if (it < 0) Int.MAX_VALUE else it } }
    val locale = strings.configuration.locales[0]
    val searchable = remember(locale) {
        sections.map { section -> SearchableSection(section.key, strings.getString(section.title) + " " + strings.getString(section.summary),
            section.items.map { item -> item.labels.joinToString(" ") { strings.getString(it) } }) }
    }
    val matches = remember(query, searchable) { if (query.isBlank()) null else searchSettings(query, searchable) }
    val visible = if (matches == null) sections else sections.filter { it.key in matches }
    val blocks = visible.groupBy { it.theme }
    // Listenplatz einer Gruppe: davor stehen Ladebalken oder Fehler und je Block eine Überschrift
    val lead = (if (state.settingsLoading) 1 else 0) + (if (state.settingsError != null) 1 else 0)
    fun position(key: String): Int {
        var index = lead
        // Aus der vollen Liste: gesprungen wird nur ohne Suche, ein eben geleerter Suchtext gilt hier noch
        sections.groupBy { it.theme }.values.forEach { members -> index++; members.forEach { if (it.key == key) return index; index++ } }
        return 0
    }
    // Die Anfrage erst nach dem Sprung löschen: ihr Wechsel startet diesen Block neu und bräche ihn sonst vorher ab
    LaunchedEffect(requested) { requested?.let { try { query = ""; opened = it; withFrameNanos {}; list.scrollToItem(position(it)) } finally { if (settingsRequest.value == it) settingsRequest.value = null } } }

    Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal))) {
        Row(Modifier.padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) { Icon(LumaIcons.ArrowBack, strings.getString(R.string.back)) }
            Text(strings.getString(R.string.settings), Modifier.semantics { heading() }, fontSize = 24.sp, fontWeight = FontWeight.SemiBold)
        }
        SettingsSearchField(query, { query = it }, Modifier.align(Alignment.CenterHorizontally).padding(horizontal = 20.dp, vertical = 4.dp).widthIn(max = 720.dp).fillMaxWidth())
        LazyColumn(state = list, modifier = Modifier.fillMaxWidth().weight(1f).semantics { contentDescription = strings.getString(R.string.settings) },
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            val column = Modifier.widthIn(max = 720.dp).fillMaxWidth()
            if (state.settingsLoading) item(key = "loading") { LinearProgressIndicator(column) }
            state.settingsError?.let { error -> item(key = "error") {
                Surface(column, shape = RoundedCornerShape(16.dp), color = MaterialTheme.colorScheme.errorContainer) {
                    Row(Modifier.padding(start = 16.dp, end = 8.dp, top = 6.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(error, Modifier.weight(1f), color = MaterialTheme.colorScheme.onErrorContainer, style = MaterialTheme.typography.bodyMedium)
                        TextButton(onClick = onRetrySettings) { Text(strings.getString(R.string.retry_settings)) }
                    }
                }
            } }
            if (matches != null && visible.isEmpty()) item(key = "empty") {
                Column(column.padding(vertical = 32.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(LumaIcons.Search, null, Modifier.size(32.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(strings.getString(R.string.settings2_search_empty, query.trim()), Modifier.padding(top = 8.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            blocks.forEach { (theme, members) ->
                item(key = "theme-$theme") { SettingsTheme(strings.getString(theme), column) }
                itemsIndexed(members, key = { _, section -> section.key }) { index, section ->
                    val shown = matches?.get(section.key)
                    val open = if (matches != null) section.key !in closedInSearch else section.key == opened
                    Box(column) { SettingsCategory(strings.getString(section.title), open, onToggle = {
                        if (matches != null) closedInSearch = if (open) closedInSearch + section.key else closedInSearch - section.key
                        else {
                            opened = if (open) null else section.key
                            // Klappt darüber eine lange Gruppe zu, rutschte die angetippte sonst aus dem Bild; ganz unten bliebe ihr Inhalt verdeckt
                            if (!open) scope.launch {
                                delay(350)
                                if (opened != section.key) return@launch
                                val item = list.layoutInfo.visibleItemsInfo.firstOrNull { it.key == section.key }
                                if (item == null || item.offset < 0) list.animateScrollToItem(position(section.key))
                                else minOf(item.offset, item.offset + item.size - list.layoutInfo.viewportEndOffset + list.layoutInfo.afterContentPadding).let { hidden -> if (hidden > 0) list.animateScrollBy(hidden.toFloat()) }
                            }
                        }
                    }, icon = section.icon, summary = strings.getString(section.summary), first = index == 0, last = index == members.lastIndex,
                        badge = if (section.key == "update" && updateWaiting) strings.getString(R.string.settings2_update_badge) else null,
                        attention = when { section.key in problems -> MaterialTheme.colorScheme.error; section.key == "update" && updateWaiting -> MaterialTheme.colorScheme.primary; else -> null },
                        problem = if (section.key in problems) strings.getString(when (section.key) { "cloud" -> R.string.notice_cloud_summary; else -> R.string.notice_access_summary }) else null) {
                        section.items.forEachIndexed { i, item -> if (shown == null || i in shown) item.content() }
                    } }
                }
            }
            // Abstand zur Navigationsleiste nur, wenn ihn nicht schon ein äußerer Rahmen abzieht
            item(key = "insets") { Spacer(Modifier.windowInsetsBottomHeight(WindowInsets.safeDrawing)) }
        }
    }
}

@Composable
private fun SettingsSearchField(query: String, onQuery: (String) -> Unit, modifier: Modifier) {
    val strings = appStrings()
    val hint = strings.getString(R.string.settings2_search_hint)
    Surface(modifier.heightIn(min = 44.dp), shape = RoundedCornerShape(22.dp), color = MaterialTheme.colorScheme.surfaceContainerHigh) {
        Row(Modifier.padding(start = 14.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(LumaIcons.Search, null, Modifier.size(20.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
            Box(Modifier.weight(1f).padding(start = 10.dp), contentAlignment = Alignment.CenterStart) {
                if (query.isEmpty()) Text(hint, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                BasicTextField(query, onQuery, Modifier.fillMaxWidth().semantics { contentDescription = hint }, singleLine = true,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    textStyle = MaterialTheme.typography.bodyLarge.copy(color = MaterialTheme.colorScheme.onSurface), cursorBrush = SolidColor(MaterialTheme.colorScheme.primary))
            }
            if (query.isNotEmpty()) IconButton(onClick = { onQuery("") }, Modifier.size(36.dp)) { Icon(LumaIcons.Close, strings.getString(R.string.clear_search), Modifier.size(18.dp)) }
        }
    }
}

@Composable
private fun buildSections(state: GalleryState, onSettings: (AppSettings) -> Unit, language: AppLanguage, onLanguage: (AppLanguage) -> Unit,
    onImport: () -> Unit, onTrash: () -> Unit, onFiles: () -> Unit, onSaveBackup: () -> Unit, onReadBackup: () -> Unit,
    onSaveArchive: () -> Unit, onReadArchive: () -> Unit, onCancelBackup: () -> Unit, onPermissions: () -> Unit, onSort: () -> Unit): List<SettingSection> {
    val strings = appStrings()
    val s = state.settings
    val ready = state.settingsReady
    fun item(vararg labels: Int, content: @Composable () -> Unit) = SettingItem(labels.toList(), content)
    @Composable fun toggle(title: Int, hint: Int?, checked: Boolean, change: (Boolean) -> AppSettings) =
        SettingSwitch(strings.getString(title), hint?.let { strings.getString(it) }, checked, ready) { onSettings(change(it)) }
    return listOf(
        SettingSection("appearance", R.string.settings3_look, R.string.settings3_look_title, R.string.settings3_look_summary, LumaIcons.Palette, listOf(
            item(R.string.settings2_theme, *ThemeMode.entries.map { it.labelRes }.toIntArray()) {
                ChoiceChips(strings.getString(R.string.settings2_theme), ThemeMode.entries, s.theme, ready, { strings.getString(it.labelRes) }) { onSettings(s.copy(theme = it)) }
            },
            item(R.string.pure_black, R.string.pure_black_hint) { toggle(R.string.pure_black, R.string.pure_black_hint, s.pureBlack) { s.copy(pureBlack = it) } },
            item(R.string.accent_color, R.string.system_colors, R.string.create_color) {
                SettingHead(strings.getString(R.string.accent_color))
                AccentPicker(s, ready, systemOption = true, onChange = onSettings)
            },
        )),
        SettingSection("display", R.string.settings3_look, R.string.settings3_display_title, R.string.settings3_display_summary, LumaIcons.TextSize, listOf(
            item(R.string.settings2_text_size, *TextSize.entries.map { it.labelRes }.toIntArray()) {
                ChoiceChips(strings.getString(R.string.settings2_text_size), TextSize.entries, s.textSize, ready, { strings.getString(it.labelRes) }) { onSettings(s.copy(textSize = it)) }
            },
            item(R.string.settings2_nav_labels, R.string.settings2_nav_labels_hint) { toggle(R.string.settings2_nav_labels, R.string.settings2_nav_labels_hint, s.navLabels) { s.copy(navLabels = it) } },
            item(R.string.thumbnail_animation) { toggle(R.string.thumbnail_animation, null, s.thumbnailAnimations) { s.copy(thumbnailAnimations = it) } },
            item(R.string.language_title, R.string.choose_language, R.string.language_hint) {
                SettingHead(strings.getString(R.string.language_title))
                LanguageControls(language, onLanguage)
            },
        )),
        SettingSection("gallery", R.string.settings3_media, R.string.settings3_grid_title, R.string.settings_gallery_summary, LumaIcons.PhotoLibrary, listOf(
            item(R.string.gallery_grid, R.string.pinch_grid_hint) {
                ChoiceChips(strings.getString(R.string.gallery_grid), (2..8).toList(), s.columns, ready, { "$it" }) { onSettings(s.copy(columns = it)) }
                SettingNote(strings.getString(R.string.pinch_grid_hint))
            },
            item(R.string.tile_style, *TileStyle.entries.map { it.labelRes }.toIntArray()) {
                ChoiceChips(strings.getString(R.string.tile_style), TileStyle.entries, s.tileStyle, ready, { strings.getString(it.labelRes) }) { onSettings(s.copy(tileStyle = it)) }
            },
            item(R.string.sort_media, R.string.sort_descending, *MediaSort.entries.map { it.labelRes }.toIntArray()) {
                SettingRow(strings.getString(R.string.sort_media), enabled = ready, note = strings.getString(s.sort.labelRes), onClick = onSort)
            },
            item(R.string.date_headers, R.string.date_headers_hint) { toggle(R.string.date_headers, R.string.date_headers_hint, s.groupByDay) { s.copy(groupByDay = it) } },
            item(R.string.scrubber_always, R.string.scrubber_always_hint) { toggle(R.string.scrubber_always, R.string.scrubber_always_hint, s.scrubberAlways) { s.copy(scrubberAlways = it) } },
            item(R.string.show_video_length) { toggle(R.string.show_video_length, null, s.showVideoLength) { s.copy(showVideoLength = it) } },
            item(R.string.auto_play_videos, R.string.auto_play_videos_hint) { toggle(R.string.auto_play_videos, R.string.auto_play_videos_hint, s.autoPlayVideos) { s.copy(autoPlayVideos = it) } },
            item(R.string.remember_grid) { toggle(R.string.remember_grid, null, s.rememberGrid) { s.copy(rememberGrid = it) } },
        )),
        SettingSection("albums", R.string.settings3_media, R.string.albums, R.string.settings2_albums_summary, LumaIcons.FolderOpen, listOf(
            item(R.string.settings2_album_sort, *AlbumSort.entries.map { it.labelRes }.toIntArray()) {
                ChoiceChips(strings.getString(R.string.settings2_album_sort), AlbumSort.entries, s.albumSort, ready, { strings.getString(it.labelRes) }) { onSettings(s.copy(albumSort = it)) }
            },
            item(R.string.album_columns) {
                ChoiceChips(strings.getString(R.string.album_columns), (2..4).toList(), s.albumColumns, ready, { "$it" }) { onSettings(s.copy(albumColumns = it)) }
            },
            item(R.string.settings_show_albums) {
                toggle(R.string.settings_show_albums, null, "albums" !in s.hiddenSections) { s.copy(hiddenSections = if (it) s.hiddenSections - "albums" else s.hiddenSections + "albums") }
            },
            item(R.string.settings_show_shortcuts, R.string.shortcuts_reset) {
                toggle(R.string.settings_show_shortcuts, null, "shortcuts" !in s.hiddenSections) { s.copy(hiddenSections = if (it) s.hiddenSections - "shortcuts" else s.hiddenSections + "shortcuts") }
                if ("shortcuts" !in s.hiddenSections) ShortcutEditor(s.shortcuts, state.albums) { onSettings(s.copy(shortcuts = it)) }
            },
        )),
        SettingSection("editor", R.string.settings3_media, R.string.settings3_editor_title, R.string.settings_editor_summary, LumaIcons.Tune, listOf(
            item(R.string.tool_order, *PhotoToolPage.entries.filter { page -> ORDERED_TOOLS.any { page.name in it.second } }.map { it.labelRes }.toIntArray()) { ToolOrderControls(s, ready, onSettings) },
        )),
        SettingSection("trash", R.string.settings3_media, R.string.trash, R.string.settings3_trash_summary, LumaIcons.DeleteOutline, listOf(
            item(R.string.open_trash, R.string.trash_settings_hint) {
                SettingRow(strings.getString(R.string.open_trash), note = strings.getString(R.string.trash_settings_hint), extra = { if (state.trash.isNotEmpty()) CountBadge(state.trash.size) }, onClick = onTrash)
            },
            item(R.string.retention_days, R.string.retention_hint, R.string.delete_immediately_hint, R.string.retention_system_limit) {
                // Erst beim Loslassen speichern, nicht bei jedem Zug über den Regler
                var days by remember(s.trashDays) { mutableIntStateOf(s.trashDays) }
                EditorSlider(strings.getString(R.string.retention_days), days.toFloat(), 0f..30f, { days = it.toInt() }, { if (days != s.trashDays) onSettings(s.copy(trashDays = days)) }, whole = true)
                SettingNote(strings.getString(if (days == 0) R.string.delete_immediately_hint else R.string.retention_hint))
                SettingNote(strings.getString(R.string.retention_system_limit))
            },
        )),
        SettingSection("review", R.string.settings3_use, R.string.review_title, R.string.settings3_review_summary, LumaIcons.Review, listOf(
            item(R.string.review_gestures, R.string.review_settings_hint, R.string.review_swipe_enabled, R.string.review_playful, R.string.review_playful_hint,
                R.string.review_left, R.string.review_right, R.string.review_up, *ReviewAction.entries.map { it.labelRes }.toIntArray()) { ReviewGestureSettings(s, ready, onSettings) },
            item(R.string.settings2_review_sound, R.string.settings2_review_sound_hint) { toggle(R.string.settings2_review_sound, R.string.settings2_review_sound_hint, s.reviewSound) { s.copy(reviewSound = it) } },
        )),
        SettingSection("gestures", R.string.settings3_use, R.string.gestures_title, R.string.settings3_gestures_summary, LumaIcons.Gesture, listOf(
            item(R.string.gestures_viewer, R.string.gesture_swipe_up, R.string.gesture_swipe_down, R.string.gesture_double_tap, *ViewerGesture.entries.map { it.labelRes }.toIntArray()) {
                SettingHead(strings.getString(R.string.gestures_viewer))
                GestureChoice(strings.getString(R.string.gesture_swipe_up), LumaIcons.ArrowUpward, ViewerGesture.swipes, s.swipeUp, ready, { strings.getString(it.labelRes) }) { onSettings(s.copy(swipeUp = it)) }
                GestureChoice(strings.getString(R.string.gesture_swipe_down), LumaIcons.ArrowDownward, ViewerGesture.swipes, s.swipeDown, ready, { strings.getString(it.labelRes) }) { onSettings(s.copy(swipeDown = it)) }
                GestureChoice(strings.getString(R.string.gesture_double_tap), LumaIcons.Gesture, ViewerGesture.taps, s.doubleTap, ready, { strings.getString(it.labelRes) }) { onSettings(s.copy(doubleTap = it)) }
            },
            item(R.string.gestures_grid, R.string.gesture_pinch, R.string.gesture_drag_select, R.string.gesture_drag_select_hint) {
                SettingHead(strings.getString(R.string.gestures_grid))
                toggle(R.string.gesture_pinch, null, s.pinchColumns) { s.copy(pinchColumns = it) }
                toggle(R.string.gesture_drag_select, R.string.gesture_drag_select_hint, s.dragSelect) { s.copy(dragSelect = it) }
            },
        )),
        SettingSection("export", R.string.settings3_use, R.string.settings3_notices_title, R.string.settings3_notices_summary, LumaIcons.Notifications, listOf(
            item(R.string.export_notifications_enable, R.string.export_notifications_hint, R.string.notification_settings) { ExportNotificationControls() },
            item(R.string.notices_title, R.string.notices_hint, *de.luma.gallery.Notices.Kind.entries.map { it.label }.toIntArray()) { NoticeControls() },
        )),
        SettingSection("storage", R.string.settings3_data, R.string.settings3_storage_title, R.string.settings_storage_summary, LumaIcons.Storage, listOf(
            item(R.string.file_tools, R.string.open_storage) {
                SettingRow(strings.getString(R.string.file_tools), onClick = onFiles)
                SettingRow(strings.getString(R.string.open_storage), onClick = onImport)
            },
            item(R.string.backup_title, R.string.backup_hint, R.string.backup_save, R.string.backup_open) {
                SettingHead(strings.getString(R.string.backup_title))
                SettingNote(strings.getString(R.string.backup_hint))
                SettingRow(strings.getString(R.string.backup_save), enabled = !state.backupBusy, onClick = onSaveBackup)
                SettingRow(strings.getString(R.string.backup_open), enabled = !state.backupBusy, onClick = onReadBackup)
            },
            item(R.string.settings3_archive, R.string.archive_hint, R.string.archive_save, R.string.archive_open) {
                SettingHead(strings.getString(R.string.settings3_archive))
                SettingNote(strings.getString(R.string.archive_hint))
                SettingRow(strings.getString(R.string.archive_save), enabled = !state.backupBusy, onClick = onSaveArchive)
                SettingRow(strings.getString(R.string.archive_open), enabled = !state.backupBusy, onClick = onReadArchive)
                if (state.backupBusy) {
                    LinearProgressIndicator(Modifier.fillMaxWidth())
                    TextButton(onClick = onCancelBackup) { Text(strings.getString(R.string.cancel)) }
                }
            },
        )),
        SettingSection("cloud", R.string.settings3_data, R.string.cloud_title, R.string.settings_cloud_summary, LumaIcons.Cloud, listOf(
            item(R.string.cloud_automatic, R.string.cloud_wifi, R.string.cloud_charging, R.string.cloud_mirror, R.string.cloud_interval, R.string.cloud_choose_folder,
                R.string.cloud_sync_now, R.string.cloud_provider_hint, R.string.cloud_restore_hint, R.string.photos, R.string.videos) { CloudBackupControls() },
        )),
        SettingSection("privacy", R.string.settings3_data, R.string.settings2_privacy_title, R.string.settings3_privacy_summary, LumaIcons.PrivacyTip, listOf(
            item(R.string.permissions_title) {
                SettingRow(strings.getString(R.string.permissions_title), onClick = onPermissions)
            },
            item(R.string.share_no_location, R.string.share_no_location_hint) { toggle(R.string.share_no_location, R.string.share_no_location_hint, s.shareWithoutLocation) { s.copy(shareWithoutLocation = it) } },
            item(R.string.share_photo_size, R.string.share_photo_size_hint, *ShareSize.entries.map { it.labelRes }.toIntArray()) {
                ChoiceChips(strings.getString(R.string.share_photo_size), ShareSize.entries, s.shareSize, ready, { strings.getString(it.labelRes) }) { onSettings(s.copy(shareSize = it)) }
                SettingNote(strings.getString(R.string.share_photo_size_hint))
            },
            item(R.string.privacy_title, R.string.privacy_hint, R.string.privacy_details) {
                SettingHead(strings.getString(R.string.privacy_title))
                SettingNote(strings.getString(R.string.privacy_hint))
                PrivacyControls()
            },
        )),
        SettingSection("update", R.string.settings3_data, R.string.settings3_update_title, R.string.settings3_update_summary, LumaIcons.Download, listOf(
            item(R.string.update_check, R.string.update_automatic, R.string.settings2_keep_file, R.string.settings2_keep_file_hint, R.string.whats_new, R.string.settings2_changelog_all, R.string.update_privacy) { UpdateControls() },
            item(R.string.open_source_licenses, R.string.open_source_licenses_hint) { OpenSourceLicenses() },
        )),
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun <T> ChoiceChips(title: String, options: List<T>, selected: T, enabled: Boolean, label: (T) -> String, onSelect: (T) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        SettingHead(title)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            options.forEach { option -> ChoiceChip(option == selected, enabled, { onSelect(option) }) { Text(label(option)) } }
        }
    }
}

@Composable
internal fun <T> GestureChoice(title: String, icon: ImageVector, options: List<T>, selected: T, enabled: Boolean, label: (T) -> String, onSelect: (T) -> Unit) {
    var menu by remember { mutableStateOf(false) }
    // Der Titel darf umbrechen; erst wenn sein längstes Wort nicht mehr passt (schmal, große Schrift, lange Auswahl), rutscht der Knopf darunter
    FlowRow(Modifier.fillMaxWidth()) {
        Row(Modifier.weight(1f).heightIn(min = 52.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, null, Modifier.size(20.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(title, Modifier.padding(horizontal = 12.dp), style = MaterialTheme.typography.bodyLarge)
        }
        Box(Modifier.align(Alignment.CenterVertically)) {
            OutlinedButton(onClick = { menu = true }, enabled = enabled) {
                Text(label(selected)); Spacer(Modifier.width(4.dp)); Icon(LumaIcons.ChevronDown, null, Modifier.size(18.dp))
            }
            DropdownMenu(menu, { menu = false }) {
                options.forEach { option ->
                    DropdownMenuItem(text = { Text(label(option)) }, trailingIcon = { if (option == selected) Icon(LumaIcons.Check, null) },
                        onClick = { menu = false; onSelect(option) })
                }
            }
        }
    }
}

@Composable
internal fun SettingSwitch(title: String, hint: String?, checked: Boolean, enabled: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).toggleable(checked, enabled, Role.Switch, onChange).padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f).padding(end = 12.dp)) {
            Text(title)
            if (hint != null) Text(hint, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(checked, null, enabled = enabled)
    }
}

@Composable
private fun NoticeControls() {
    val strings = appStrings()
    val context = androidx.compose.ui.platform.LocalContext.current
    SettingHead(strings.getString(R.string.notices_title))
    SettingNote(strings.getString(R.string.notices_hint))
    de.luma.gallery.Notices.Kind.entries.forEach { kind ->
        var on by remember { mutableStateOf(de.luma.gallery.Notices.enabled(context, kind)) }
        SettingSwitch(strings.getString(kind.label), null, on, true) { on = it; de.luma.gallery.Notices.enabled(context, kind, it) }
    }
}
