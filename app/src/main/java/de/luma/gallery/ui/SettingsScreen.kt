package de.luma.gallery.ui

import de.luma.gallery.R
import de.luma.gallery.BuildConfig
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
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
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import de.luma.gallery.GalleryState
import de.luma.gallery.Updater
import de.luma.gallery.model.*
import de.luma.gallery.localization.AppLanguage
import java.text.Normalizer
import java.util.Locale

/** Von einer Hinweis-Benachrichtigung angefragter Bereich, der beim Öffnen aufgeklappt wird. */
internal val settingsRequest = mutableStateOf<String?>(null)

private class SettingItem(val labels: List<Int>, val content: @Composable () -> Unit)
private class SettingSection(val key: String, val title: Int, val summary: Int, val icon: ImageVector, val items: List<SettingItem>)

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
    // Beim Öffnen alles zugeklappt; während der Suche sind Treffer offen, bis man sie selbst zuklappt
    var opened by rememberSaveable { mutableStateOf(listOf<String>()) }
    var closedInSearch by remember(query) { mutableStateOf(setOf<String>()) }
    val updateWaiting = Updater.infoOf(Updater.state) != null
    val problems = de.luma.gallery.Notices.problems
    // Reihenfolge nur beim Öffnen festlegen, damit nichts springt, während man im Bereich ist
    // Von einer Benachrichtigung angefragter Bereich zuerst, dann Probleme, dann ein wartendes Update
    var first by remember { mutableStateOf(listOfNotNull(settingsRequest.value) + problems + listOfNotNull("update".takeIf { updateWaiting })) }
    val list = androidx.compose.foundation.lazy.rememberLazyListState()
    val requested by settingsRequest
    LaunchedEffect(requested) { requested?.let { opened = listOf(it); query = ""; first = listOf(it) + (first - it); settingsRequest.value = null; list.scrollToItem(0) } }
    if (sorting) MediaSortDialog(sortChoice ?: state.settings, { sorting = false }, onSort)

    val sections = buildSections(state, onSettings, language, onLanguage, onImport, onTrash, onFiles, onSaveBackup, onReadBackup, onSaveArchive, onReadArchive, onCancelBackup, onPermissions) { sorting = true }
        .sortedBy { section -> first.indexOf(section.key).let { if (it < 0) Int.MAX_VALUE else it } }
    val locale = strings.configuration.locales[0]
    val searchable = remember(locale, first) {
        sections.map { section -> SearchableSection(section.key, strings.getString(section.title) + " " + strings.getString(section.summary),
            section.items.map { item -> item.labels.joinToString(" ") { strings.getString(it) } }) }
    }
    val matches = remember(query, searchable) { if (query.isBlank()) null else searchSettings(query, searchable) }

    Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal))) {
        Row(Modifier.padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) { Icon(LumaIcons.ArrowBack, strings.getString(R.string.back)) }
            Text(strings.getString(R.string.settings), fontSize = 24.sp, fontWeight = FontWeight.SemiBold)
        }
        SettingsSearchField(query, { query = it }, Modifier.align(Alignment.CenterHorizontally).padding(horizontal = 20.dp, vertical = 4.dp).widthIn(max = 720.dp).fillMaxWidth())
        LazyColumn(state = list, modifier = Modifier.fillMaxWidth().weight(1f).semantics { contentDescription = strings.getString(R.string.settings) },
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 40.dp), verticalArrangement = Arrangement.spacedBy(10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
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
            val visible = if (matches == null) sections else sections.filter { it.key in matches }
            if (matches != null && visible.isEmpty()) item(key = "empty") {
                Column(column.padding(vertical = 32.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(LumaIcons.Search, null, Modifier.size(32.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(strings.getString(R.string.settings2_search_empty, query.trim()), Modifier.padding(top = 8.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            items(visible, key = { it.key }) { section ->
                val shown = matches?.get(section.key)
                val open = if (matches != null) section.key !in closedInSearch else section.key in opened
                Box(column) { SettingsCategory(strings.getString(section.title), open, onToggle = {
                    if (matches != null) closedInSearch = if (open) closedInSearch + section.key else closedInSearch - section.key
                    else opened = if (open) opened - section.key else opened + section.key
                }, icon = section.icon, summary = strings.getString(section.summary),
                    badge = if (section.key == "update" && updateWaiting) strings.getString(R.string.settings2_update_badge) else null,
                    attention = when { section.key in problems -> MaterialTheme.colorScheme.error; section.key == "update" && updateWaiting -> MaterialTheme.colorScheme.primary; else -> null },
                    problem = if (section.key in problems) strings.getString(when (section.key) { "cloud" -> R.string.notice_cloud_summary; else -> R.string.notice_access_summary }) else null) {
                    section.items.forEachIndexed { i, item -> if (shown == null || i in shown) item.content() }
                } }
            }
            item(key = "version") { Text("${strings.getString(R.string.app_name)} · ${BuildConfig.VERSION_NAME}", Modifier.padding(vertical = 8.dp), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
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
        SettingSection("appearance", R.string.appearance_title, R.string.settings2_appearance_summary, LumaIcons.Palette, listOf(
            item(R.string.settings2_theme, *ThemeMode.entries.map { it.labelRes }.toIntArray()) {
                ChoiceChips(strings.getString(R.string.settings2_theme), ThemeMode.entries, s.theme, ready, { strings.getString(it.labelRes) }) { onSettings(s.copy(theme = it)) }
            },
            item(R.string.pure_black, R.string.pure_black_hint) { toggle(R.string.pure_black, R.string.pure_black_hint, s.pureBlack) { s.copy(pureBlack = it) } },
            item(R.string.accent_color, R.string.system_colors, R.string.create_color) {
                Text(strings.getString(R.string.accent_color), style = MaterialTheme.typography.titleSmall)
                AccentPicker(s, ready, systemOption = true, onChange = onSettings)
            },
            item(R.string.settings2_text_size, *TextSize.entries.map { it.labelRes }.toIntArray()) {
                ChoiceChips(strings.getString(R.string.settings2_text_size), TextSize.entries, s.textSize, ready, { strings.getString(it.labelRes) }) { onSettings(s.copy(textSize = it)) }
            },
            item(R.string.settings2_nav_labels, R.string.settings2_nav_labels_hint) { toggle(R.string.settings2_nav_labels, R.string.settings2_nav_labels_hint, s.navLabels) { s.copy(navLabels = it) } },
            item(R.string.thumbnail_animation) { toggle(R.string.thumbnail_animation, null, s.thumbnailAnimations) { s.copy(thumbnailAnimations = it) } },
            item(R.string.language_title, R.string.choose_language, R.string.language_hint) {
                SettingsLabel(strings.getString(R.string.language_title))
                LanguageControls(language, onLanguage)
            },
        )),
        SettingSection("gallery", R.string.category_gallery, R.string.settings_gallery_summary, LumaIcons.PhotoLibrary, listOf(
            item(R.string.gallery_grid, R.string.pinch_grid_hint) {
                ChoiceChips(strings.getString(R.string.gallery_grid), (2..8).toList(), s.columns, ready, { "$it" }) { onSettings(s.copy(columns = it)) }
                Text(strings.getString(R.string.pinch_grid_hint), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            },
            item(R.string.tile_style, *TileStyle.entries.map { it.labelRes }.toIntArray()) {
                ChoiceChips(strings.getString(R.string.tile_style), TileStyle.entries, s.tileStyle, ready, { strings.getString(it.labelRes) }) { onSettings(s.copy(tileStyle = it)) }
            },
            item(R.string.sort_media, R.string.sort_descending, *MediaSort.entries.map { it.labelRes }.toIntArray()) {
                FilledTonalButton(onClick = onSort, enabled = ready, modifier = Modifier.fillMaxWidth()) {
                    Icon(LumaIcons.Sort, null, Modifier.size(18.dp)); Spacer(Modifier.width(8.dp))
                    Text(strings.getString(R.string.sort_media) + ": " + strings.getString(s.sort.labelRes))
                }
            },
            item(R.string.date_headers, R.string.date_headers_hint) { toggle(R.string.date_headers, R.string.date_headers_hint, s.groupByDay) { s.copy(groupByDay = it) } },
            item(R.string.scrubber_always, R.string.scrubber_always_hint) { toggle(R.string.scrubber_always, R.string.scrubber_always_hint, s.scrubberAlways) { s.copy(scrubberAlways = it) } },
            item(R.string.show_video_length) { toggle(R.string.show_video_length, null, s.showVideoLength) { s.copy(showVideoLength = it) } },
            item(R.string.auto_play_videos, R.string.auto_play_videos_hint) { toggle(R.string.auto_play_videos, R.string.auto_play_videos_hint, s.autoPlayVideos) { s.copy(autoPlayVideos = it) } },
            item(R.string.remember_grid) { toggle(R.string.remember_grid, null, s.rememberGrid) { s.copy(rememberGrid = it) } },
        )),
        SettingSection("albums", R.string.settings_albums_page, R.string.settings2_albums_summary, LumaIcons.Grid, listOf(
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
        SettingSection("review", R.string.review_title, R.string.settings2_review_summary, LumaIcons.Review, listOf(
            item(R.string.settings2_review_sound, R.string.settings2_review_sound_hint) { toggle(R.string.settings2_review_sound, R.string.settings2_review_sound_hint, s.reviewSound) { s.copy(reviewSound = it) } },
        )),
        SettingSection("gestures", R.string.gestures_title, R.string.gestures_summary, LumaIcons.Gesture, listOf(
            item(R.string.gestures_viewer, R.string.gesture_swipe_up, R.string.gesture_swipe_down, R.string.gesture_double_tap, *ViewerGesture.entries.map { it.labelRes }.toIntArray()) {
                SettingsLabel(strings.getString(R.string.gestures_viewer))
                GestureChoice(strings.getString(R.string.gesture_swipe_up), LumaIcons.ArrowUpward, ViewerGesture.swipes, s.swipeUp, ready) { onSettings(s.copy(swipeUp = it)) }
                GestureChoice(strings.getString(R.string.gesture_swipe_down), LumaIcons.ArrowDownward, ViewerGesture.swipes, s.swipeDown, ready) { onSettings(s.copy(swipeDown = it)) }
                GestureChoice(strings.getString(R.string.gesture_double_tap), LumaIcons.Gesture, ViewerGesture.taps, s.doubleTap, ready) { onSettings(s.copy(doubleTap = it)) }
            },
            item(R.string.gestures_grid, R.string.gesture_pinch, R.string.gesture_drag_select, R.string.gesture_drag_select_hint) {
                SettingsLabel(strings.getString(R.string.gestures_grid))
                toggle(R.string.gesture_pinch, null, s.pinchColumns) { s.copy(pinchColumns = it) }
                toggle(R.string.gesture_drag_select, R.string.gesture_drag_select_hint, s.dragSelect) { s.copy(dragSelect = it) }
            },
            item(R.string.review_gestures, R.string.review_settings_hint, R.string.review_swipe_enabled, R.string.review_playful, R.string.review_playful_hint,
                R.string.review_left, R.string.review_right, R.string.review_up, *ReviewAction.entries.map { it.labelRes }.toIntArray()) { ReviewGestureSettings(s, ready, onSettings) },
        )),
        SettingSection("editor", R.string.category_editor, R.string.settings_editor_summary, LumaIcons.Tune, listOf(
            item(R.string.tool_order, *PhotoToolPage.entries.map { it.labelRes }.toIntArray()) { ToolOrderControls(s, ready, onSettings) },
        )),
        SettingSection("export", R.string.category_export, R.string.settings2_export_summary, LumaIcons.Save, listOf(
            item(R.string.export_notifications_enable, R.string.export_notifications_hint, R.string.notification_settings) { ExportNotificationControls() },
        )),
        SettingSection("trash", R.string.trash_retention, R.string.settings_trash_summary, LumaIcons.DeleteOutline, listOf(
            item(R.string.retention_days, R.string.retention_hint, R.string.delete_immediately_hint, R.string.retention_system_limit) {
                // Erst beim Loslassen speichern, nicht bei jedem Zug über den Regler
                var days by remember(s.trashDays) { mutableIntStateOf(s.trashDays) }
                EditorSlider(strings.getString(R.string.retention_days), days.toFloat(), 0f..30f, { days = it.toInt() }, { if (days != s.trashDays) onSettings(s.copy(trashDays = days)) })
                Text(strings.getString(if (days == 0) R.string.delete_immediately_hint else R.string.retention_hint), style = MaterialTheme.typography.bodySmall)
                Text(strings.getString(R.string.retention_system_limit), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            },
            item(R.string.open_trash, R.string.trash_settings_hint) {
                OutlinedButton(onClick = onTrash, modifier = Modifier.fillMaxWidth()) { Icon(LumaIcons.DeleteOutline, null); Spacer(Modifier.width(8.dp)); Text(strings.getString(R.string.open_trash)); if (state.trash.isNotEmpty()) { Spacer(Modifier.width(8.dp)); CountBadge(state.trash.size) } }
                Text(strings.getString(R.string.trash_settings_hint), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            },
        )),
        SettingSection("storage", R.string.category_storage, R.string.settings_storage_summary, LumaIcons.Storage, listOf(
            item(R.string.file_tools, R.string.open_storage) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = onFiles, modifier = Modifier.weight(1f)) { Icon(LumaIcons.FolderOpen, null, Modifier.size(18.dp)); Spacer(Modifier.width(6.dp)); Text(strings.getString(R.string.file_tools)) }
                    OutlinedButton(onClick = onImport, modifier = Modifier.weight(1f)) { Text(strings.getString(R.string.open_storage)) }
                }
            },
            item(R.string.backup_hint, R.string.backup_save, R.string.backup_open) {
                Text(strings.getString(R.string.backup_hint), style = MaterialTheme.typography.bodySmall)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = onSaveBackup, enabled = !state.backupBusy, modifier = Modifier.weight(1f)) { Text(strings.getString(R.string.backup_save)) }
                    OutlinedButton(onClick = onReadBackup, enabled = !state.backupBusy, modifier = Modifier.weight(1f)) { Text(strings.getString(R.string.backup_open)) }
                }
            },
            item(R.string.archive_hint, R.string.archive_save, R.string.archive_open) {
                Text(strings.getString(R.string.archive_hint), style = MaterialTheme.typography.bodySmall)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = onSaveArchive, enabled = !state.backupBusy, modifier = Modifier.weight(1f)) { Text(strings.getString(R.string.archive_save)) }
                    OutlinedButton(onClick = onReadArchive, enabled = !state.backupBusy, modifier = Modifier.weight(1f)) { Text(strings.getString(R.string.archive_open)) }
                }
                if (state.backupBusy) {
                    LinearProgressIndicator(Modifier.fillMaxWidth())
                    TextButton(onClick = onCancelBackup) { Text(strings.getString(R.string.cancel)) }
                }
            },
        )),
        SettingSection("cloud", R.string.cloud_title, R.string.settings_cloud_summary, LumaIcons.Cloud, listOf(
            item(R.string.cloud_automatic, R.string.cloud_wifi, R.string.cloud_charging, R.string.cloud_mirror, R.string.cloud_interval, R.string.cloud_choose_folder,
                R.string.cloud_sync_now, R.string.cloud_provider_hint, R.string.cloud_restore_hint, R.string.photos, R.string.videos) { CloudBackupControls() },
        )),
        SettingSection("privacy", R.string.settings2_privacy_title, R.string.settings2_privacy_summary, LumaIcons.PrivacyTip, listOf(
            item(R.string.permissions_title) {
                FilledTonalButton(onClick = onPermissions, modifier = Modifier.fillMaxWidth()) { Icon(LumaIcons.PrivacyTip, null, Modifier.size(18.dp)); Spacer(Modifier.width(8.dp)); Text(strings.getString(R.string.permissions_title)) }
            },
            item(R.string.share_no_location, R.string.share_no_location_hint) { toggle(R.string.share_no_location, R.string.share_no_location_hint, s.shareWithoutLocation) { s.copy(shareWithoutLocation = it) } },
            item(R.string.share_photo_size, R.string.share_photo_size_hint, *ShareSize.entries.map { it.labelRes }.toIntArray()) {
                ChoiceChips(strings.getString(R.string.share_photo_size), ShareSize.entries, s.shareSize, ready, { strings.getString(it.labelRes) }) { onSettings(s.copy(shareSize = it)) }
                Text(strings.getString(R.string.share_photo_size_hint), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            },
            item(R.string.privacy_title, R.string.privacy_hint, R.string.privacy_details) {
                Text(strings.getString(R.string.privacy_title), fontWeight = FontWeight.Medium)
                PrivacyControls()
                Text(strings.getString(R.string.privacy_hint), color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
            },
            item(R.string.open_source_licenses, R.string.open_source_licenses_hint) { OpenSourceLicenses() },
        )),
        SettingSection("update", R.string.update_title, R.string.settings_update_summary, LumaIcons.Download, listOf(
            item(R.string.update_check, R.string.update_automatic, R.string.settings2_keep_file, R.string.settings2_keep_file_hint, R.string.whats_new, R.string.settings2_changelog_all, R.string.update_privacy) { UpdateControls() },
            item(R.string.notices_title, R.string.notices_hint, *de.luma.gallery.Notices.Kind.entries.map { it.label }.toIntArray()) { NoticeControls() },
        )),
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun <T> ChoiceChips(title: String, options: List<T>, selected: T, enabled: Boolean, label: (T) -> String, onSelect: (T) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(title, style = MaterialTheme.typography.titleSmall)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            options.forEach { option -> FilterChip(option == selected, { onSelect(option) }, { Text(label(option)) }, enabled = enabled) }
        }
    }
}

@Composable
private fun GestureChoice(title: String, icon: ImageVector, options: List<ViewerGesture>, selected: ViewerGesture, enabled: Boolean, onSelect: (ViewerGesture) -> Unit) {
    val strings = appStrings()
    var menu by remember { mutableStateOf(false) }
    Row(Modifier.fillMaxWidth().heightIn(min = 52.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, null, Modifier.size(20.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(title, Modifier.weight(1f).padding(horizontal = 12.dp))
        Box {
            OutlinedButton(onClick = { menu = true }, enabled = enabled) {
                Text(strings.getString(selected.labelRes)); Spacer(Modifier.width(4.dp)); Icon(LumaIcons.ChevronDown, null, Modifier.size(18.dp))
            }
            DropdownMenu(menu, { menu = false }) {
                options.forEach { option ->
                    DropdownMenuItem(text = { Text(strings.getString(option.labelRes)) }, trailingIcon = { if (option == selected) Icon(LumaIcons.Check, null) },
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
    SettingsLabel(strings.getString(R.string.notices_title))
    Text(strings.getString(R.string.notices_hint), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    de.luma.gallery.Notices.Kind.entries.forEach { kind ->
        var on by remember { mutableStateOf(de.luma.gallery.Notices.enabled(context, kind)) }
        SettingSwitch(strings.getString(kind.label), null, on, true) { on = it; de.luma.gallery.Notices.enabled(context, kind, it) }
    }
}
