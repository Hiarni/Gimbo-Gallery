package de.luma.gallery.ui

import de.luma.gallery.R
import de.luma.gallery.BuildConfig
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.selection.toggleable
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import de.luma.gallery.GalleryState
import de.luma.gallery.model.AppSettings
import de.luma.gallery.model.ThemeMode
import de.luma.gallery.model.TileStyle
import de.luma.gallery.localization.AppLanguage

@Composable
fun SettingsScreen(state: GalleryState, onBack: () -> Unit, onSettings: (AppSettings) -> Unit,
    onImport: () -> Unit, onTrash: () -> Unit,
    language: AppLanguage = AppLanguage.current(), onLanguage: (AppLanguage) -> Unit = { it.select() }, onRetrySettings: () -> Unit = {}, onFiles: () -> Unit = {}, onSaveBackup: () -> Unit = {}, onReadBackup: () -> Unit = {},
    onSaveArchive: () -> Unit = {}, onReadArchive: () -> Unit = {}, onCancelBackup: () -> Unit = {}, onPermissions: () -> Unit = {}) {
    val strings = appStrings()
    var sorting by remember {mutableStateOf(false)}
    val updateFirst = remember { de.luma.gallery.Updater.infoOf(de.luma.gallery.Updater.state) != null }
    if(sorting) MediaSortDialog(state.settings,{sorting=false},onSettings)
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) { Icon(LumaIcons.ArrowBack, strings.getString(R.string.back)) }
            Text(strings.getString(R.string.settings), style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.SemiBold)
        }
        // Schmale Spalte, auf breiten Bildschirmen mittig
        LazyColumn(modifier=Modifier.fillMaxWidth().semantics {contentDescription=strings.getString(R.string.settings)},contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            val column = Modifier.widthIn(max = 720.dp).fillMaxWidth()
            // Wartet ein Update, steht der Bereich ganz oben (der Update-Knopf führt hierher)
            if (updateFirst) item { Box(column) { SettingsCategory(strings.getString(R.string.update_title), initiallyOpen = de.luma.gallery.Updater.infoOf(de.luma.gallery.Updater.state) != null, icon = LumaIcons.Download, hue = 0xFF7C6CF0, summary = strings.getString(R.string.settings_update_summary)) { UpdateControls() } } }
            item { Box(column) { SettingsCategory(strings.getString(R.string.appearance_title), initiallyOpen = !updateFirst, icon = LumaIcons.Palette, hue = 0xFFE85D8A, summary = strings.getString(R.string.settings_appearance_summary)) {
                if (state.settingsLoading) LinearProgressIndicator(Modifier.fillMaxWidth())
                state.settingsError?.let { error ->
                    Text(error, color = MaterialTheme.colorScheme.error)
                    TextButton(onClick = onRetrySettings) { Text(strings.getString(R.string.retry_settings)) }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    ThemeMode.entries.forEach { mode -> FilterChip(selected = state.settings.theme == mode,
                        onClick = { onSettings(state.settings.copy(theme = mode)) }, label = { Text(strings.getString(mode.labelRes)) }, enabled = state.settingsReady) }
                }
                SettingSwitch(strings.getString(R.string.pure_black), strings.getString(R.string.pure_black_hint), state.settings.pureBlack, state.settingsReady) { onSettings(state.settings.copy(pureBlack = it)) }
                Text(strings.getString(R.string.language_title), style = MaterialTheme.typography.titleSmall)
                LanguageControls(language, onLanguage)
                Text(strings.getString(R.string.accent_color), style = MaterialTheme.typography.titleSmall)
                AccentPicker(state.settings, state.settingsReady, systemOption = true, onChange = onSettings)
            } } }
            item { Box(column) { SettingsCategory(strings.getString(R.string.category_gallery), icon = LumaIcons.PhotoLibrary, hue = 0xFF4F86D9, summary = strings.getString(R.string.settings_gallery_summary)) {
                Text(strings.getString(R.string.gallery_grid), style = MaterialTheme.typography.titleSmall)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    (2..8).forEach { count -> item { FilterChip(state.settings.columns == count,
                        { onSettings(state.settings.copy(columns = count)) }, { Text("$count") }, enabled = state.settingsReady) } }
                }
                Text(strings.getString(R.string.pinch_grid_hint),style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant)
                Text(strings.getString(R.string.tile_style), style = MaterialTheme.typography.titleSmall)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TileStyle.entries.forEach { style -> FilterChip(state.settings.tileStyle == style, { onSettings(state.settings.copy(tileStyle = style)) },
                        { Text(strings.getString(style.labelRes)) }, enabled = state.settingsReady) }
                }
                SettingSwitch(strings.getString(R.string.date_headers), strings.getString(R.string.date_headers_hint), state.settings.groupByDay, state.settingsReady) { onSettings(state.settings.copy(groupByDay = it)) }
                SettingSwitch(strings.getString(R.string.show_video_length), null, state.settings.showVideoLength, state.settingsReady) { onSettings(state.settings.copy(showVideoLength = it)) }
                SettingSwitch(strings.getString(R.string.remember_grid),null,state.settings.rememberGrid,state.settingsReady) {onSettings(state.settings.copy(rememberGrid=it))}
                SettingSwitch(strings.getString(R.string.auto_play_videos),strings.getString(R.string.auto_play_videos_hint),state.settings.autoPlayVideos,state.settingsReady) {onSettings(state.settings.copy(autoPlayVideos=it))}
                FilledTonalButton(onClick={sorting=true},enabled=state.settingsReady,modifier=Modifier.fillMaxWidth()) {
                    Icon(LumaIcons.Sort,null,Modifier.size(18.dp));Spacer(Modifier.width(8.dp))
                    Text(strings.getString(R.string.sort_media)+": "+strings.getString(state.settings.sort.labelRes))
                }
            } } }
            item { Box(column) { SettingsCategory(strings.getString(R.string.settings_albums_page), icon = LumaIcons.Grid, hue = 0xFF7C6CF0, summary = strings.getString(R.string.settings_shortcuts_summary)) {
                listOf("shortcuts" to R.string.settings_show_shortcuts, "albums" to R.string.settings_show_albums).forEach { (section, label) ->
                    SettingSwitch(strings.getString(label), null, section !in state.settings.hiddenSections, state.settingsReady) {
                        onSettings(state.settings.copy(hiddenSections = if (it) state.settings.hiddenSections - section else state.settings.hiddenSections + section))
                    }
                }
                Text(strings.getString(R.string.album_columns), style = MaterialTheme.typography.titleSmall)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    (2..4).forEach { count -> FilterChip(state.settings.albumColumns == count, { onSettings(state.settings.copy(albumColumns = count)) }, { Text("$count") }, enabled = state.settingsReady) }
                }
                if ("shortcuts" !in state.settings.hiddenSections) ShortcutEditor(state.settings.shortcuts, state.albums) { onSettings(state.settings.copy(shortcuts = it)) }
            } } }
            item { Box(column) { SettingsCategory(strings.getString(R.string.review_title), icon = LumaIcons.Review, hue = 0xFFE0853A, summary = strings.getString(R.string.settings_review_summary)) {
                ReviewGestureSettings(state.settings,state.settingsReady,onSettings)
            } } }
            item { Box(column) { SettingsCategory(strings.getString(R.string.category_editor), icon = LumaIcons.Tune, hue = 0xFF2FA39B, summary = strings.getString(R.string.settings_editor_summary)) {AppearanceControls(state.settings,state.settingsReady,onSettings)} } }
            item { Box(column) { SettingsCategory(strings.getString(R.string.category_export), icon = LumaIcons.Save, hue = 0xFF5B8DEF, summary = strings.getString(R.string.settings_export_summary)) {ExportNotificationControls()} } }
            item { Box(column) { SettingsCategory(strings.getString(R.string.trash_retention), icon = LumaIcons.DeleteOutline, hue = 0xFFE0625A, summary = strings.getString(R.string.settings_trash_summary)) {
                EditorSlider(strings.getString(R.string.retention_days),state.settings.trashDays.toFloat(),0f..30f,
                    {onSettings(state.settings.copy(trashDays=it.toInt()))},{})
                Text(strings.getString(if(state.settings.trashDays==0) R.string.delete_immediately_hint else R.string.retention_hint),style=MaterialTheme.typography.bodySmall)
                Text(strings.getString(R.string.retention_system_limit),style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant)
                OutlinedButton(onClick = onTrash, modifier = Modifier.fillMaxWidth()) {
                    Icon(LumaIcons.DeleteOutline, null); Spacer(Modifier.width(8.dp)); Text(strings.getString(R.string.open_trash))
                }
            } } }
            item { Box(column) { SettingsCategory(strings.getString(R.string.cloud_title), icon = LumaIcons.Cloud, hue = 0xFF3D9BE9, summary = strings.getString(R.string.settings_cloud_summary)) {CloudBackupControls()} } }
            item { Box(column) { SettingsCategory(strings.getString(R.string.category_storage), icon = LumaIcons.Storage, hue = 0xFFCF9A2E, summary = strings.getString(R.string.settings_storage_summary)) {
                OutlinedButton(onClick = onFiles, modifier = Modifier.fillMaxWidth()) { Icon(LumaIcons.FolderOpen, null); Spacer(Modifier.width(8.dp)); Text(strings.getString(R.string.file_tools)) }
                Text(strings.getString(R.string.backup_hint), style = MaterialTheme.typography.bodySmall)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = onSaveBackup, enabled = !state.backupBusy, modifier = Modifier.weight(1f)) { Text(strings.getString(R.string.backup_save)) }
                    OutlinedButton(onClick = onReadBackup, enabled = !state.backupBusy, modifier = Modifier.weight(1f)) { Text(strings.getString(R.string.backup_open)) }
                }
                Text(strings.getString(R.string.archive_hint), style = MaterialTheme.typography.bodySmall)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = onSaveArchive, enabled = !state.backupBusy, modifier = Modifier.weight(1f)) { Text(strings.getString(R.string.archive_save)) }
                    OutlinedButton(onClick = onReadArchive, enabled = !state.backupBusy, modifier = Modifier.weight(1f)) { Text(strings.getString(R.string.archive_open)) }
                }
                if (state.backupBusy) {
                    LinearProgressIndicator(Modifier.fillMaxWidth())
                    TextButton(onClick = onCancelBackup) { Text(strings.getString(R.string.cancel)) }
                }
                Text(strings.getString(R.string.trash_settings_hint), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            } } }
            item { Box(column) { SettingsCategory(strings.getString(R.string.settings_privacy_title), icon = LumaIcons.PrivacyTip, hue = 0xFF3FA66B, summary = strings.getString(R.string.settings_privacy_summary)) {
                SettingSwitch(strings.getString(R.string.share_no_location), strings.getString(R.string.share_no_location_hint), state.settings.shareWithoutLocation, state.settingsReady) {
                    onSettings(state.settings.copy(shareWithoutLocation = it))
                }
                OutlinedButton(onClick = onPermissions, modifier = Modifier.fillMaxWidth()) { Icon(LumaIcons.PrivacyTip, null); Spacer(Modifier.width(8.dp)); Text(strings.getString(R.string.permissions_title)) }
                Text(strings.getString(R.string.privacy_title), fontWeight = FontWeight.Medium)
                PrivacyControls()
                OpenSourceLicenses()
                Text(strings.getString(R.string.privacy_hint), color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
                OutlinedButton(onClick = onImport) { Text(strings.getString(R.string.open_storage)) }
            } } }
            if (!updateFirst) item { Box(column) { SettingsCategory(strings.getString(R.string.update_title), initiallyOpen = de.luma.gallery.Updater.infoOf(de.luma.gallery.Updater.state) != null, icon = LumaIcons.Download, hue = 0xFF7C6CF0, summary = strings.getString(R.string.settings_update_summary)) { UpdateControls() } } }
            item { Text("${strings.getString(R.string.app_name)} · ${BuildConfig.VERSION_NAME}", Modifier.padding(vertical = 12.dp), style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant) }
        }
    }
}

// Schalterzeile mit optionaler Beschreibung; die ganze Zeile ist antippbar
@Composable
internal fun SettingSwitch(title: String, hint: String?, checked: Boolean, enabled: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).toggleable(checked, enabled, Role.Switch, onChange).padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f).padding(end = 12.dp)) {
            Text(title)
            if (hint != null) Text(hint, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(checked, null, enabled = enabled)
    }
}
