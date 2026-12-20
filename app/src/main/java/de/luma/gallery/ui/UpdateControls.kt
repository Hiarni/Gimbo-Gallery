package de.luma.gallery.ui

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import de.luma.gallery.BuildConfig
import de.luma.gallery.Changelog
import de.luma.gallery.R
import de.luma.gallery.UpdateState
import de.luma.gallery.Updater
import kotlin.concurrent.thread

/** Changelog auf GitHub in der Sprache der App. */
internal fun changelogUrl(german: Boolean) = "https://github.com/Hiarni/Gimbo-Gallery/blob/main/" + if (german) "CHANGELOG.md" else "CHANGELOG.en.md"

// Aufbau wie im Gimbo Kalender: Versionskarte mit Status, darunter „Was ist neu“ nur für die installierte Version
@Composable
internal fun UpdateControls() {
    val strings = appStrings()
    val context = LocalContext.current
    val app = context.applicationContext
    val state = Updater.state
    val info = Updater.infoOf(state)
    val locale = strings.configuration.locales[0]
    val german = locale.language == "de"
    val current = remember(german) { Changelog.load(app, german).let { log -> log.firstOrNull { it.version == BuildConfig.VERSION_NAME } ?: log.firstOrNull() } }
    var automatic by remember { mutableStateOf(Updater.automatic(app)) }
    var keepFile by remember { mutableStateOf(Updater.keepFile(app)) }
    var fixesOpen by remember { mutableStateOf(false) }
    Surface(shape = RoundedCornerShape(16.dp), color = MaterialTheme.colorScheme.surfaceContainerHigh) {
        Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("${strings.getString(R.string.app_name)} ${BuildConfig.VERSION_NAME}", Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                val (badge, color) = when {
                    info != null -> strings.getString(R.string.update_badge_available, info.version) to MaterialTheme.colorScheme.tertiary
                    state is UpdateState.UpToDate -> strings.getString(R.string.update_badge_current) to MaterialTheme.colorScheme.primary
                    state is UpdateState.Failed -> strings.getString(R.string.update_badge_failed) to MaterialTheme.colorScheme.error
                    else -> null to Color.Transparent
                }
                if (badge != null) Text(badge, Modifier.background(color.copy(alpha = .15f), RoundedCornerShape(99.dp)).padding(horizontal = 10.dp, vertical = 4.dp),
                    style = MaterialTheme.typography.labelMedium, color = color)
            }
            Text(when (state) {
                UpdateState.Idle -> strings.getString(R.string.update_idle)
                UpdateState.Checking -> strings.getString(R.string.update_checking)
                UpdateState.UpToDate -> strings.getString(R.string.update_current)
                is UpdateState.Available -> strings.getString(R.string.update_available, state.info.version)
                is UpdateState.Downloading -> strings.getString(R.string.update_downloading, (state.progress * 100).toInt())
                is UpdateState.Installing -> strings.getString(R.string.update_installing)
                is UpdateState.Failed -> strings.getString(state.messageRes)
            }, style = MaterialTheme.typography.bodyMedium, color = if (state is UpdateState.Failed) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface)
            val checked = Updater.lastChecked(app)
            if (checked > 0) Text(strings.getString(R.string.update_last_checked,
                java.text.DateFormat.getDateTimeInstance(java.text.DateFormat.MEDIUM, java.text.DateFormat.SHORT, locale).format(java.util.Date(checked))),
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            when (state) {
                is UpdateState.Downloading -> LinearProgressIndicator(progress = { state.progress }, Modifier.fillMaxWidth())
                UpdateState.Checking, is UpdateState.Installing -> LinearProgressIndicator(Modifier.fillMaxWidth())
                else -> Unit
            }
            info?.notes?.takeIf { it.isNotEmpty() }?.let { notes ->
                Surface(shape = RoundedCornerShape(12.dp), color = MaterialTheme.colorScheme.primaryContainer) {
                    Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        notes.forEach { Text("✓  $it", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onPrimaryContainer) }
                    }
                }
            }
            val busy = state is UpdateState.Checking || state is UpdateState.Downloading || state is UpdateState.Installing
            if (info != null) Button(onClick = { thread { Updater.install(app) } }, enabled = !busy, modifier = Modifier.fillMaxWidth()) { Text(strings.getString(R.string.update_install)) }
            else OutlinedButton(onClick = { thread { Updater.check(app) } }, enabled = !busy, modifier = Modifier.fillMaxWidth()) { Text(strings.getString(R.string.update_check)) }
        }
    }
    SettingSwitch(strings.getString(R.string.update_automatic), null, automatic, true) { automatic = it; Updater.automatic(app, it) }
    SettingSwitch(strings.getString(R.string.settings2_keep_file), strings.getString(R.string.settings2_keep_file_hint), keepFile, true) { keepFile = it; Updater.keepFile(app, it) }
    current?.let { entry ->
        Text("${strings.getString(R.string.whats_new)} · ${entry.version}", Modifier.padding(top = 4.dp), style = MaterialTheme.typography.titleSmall)
        entry.points.forEach { Text("✓  $it", style = MaterialTheme.typography.bodySmall) }
        if (entry.fixes.isNotEmpty()) {
            TextButton(onClick = { fixesOpen = !fixesOpen }, contentPadding = PaddingValues(horizontal = 0.dp)) {
                Text(strings.getQuantityString(R.plurals.changelog_fixes, entry.fixes.size, entry.fixes.size), Modifier.weight(1f, fill = false), style = MaterialTheme.typography.labelMedium)
                Icon(LumaIcons.ChevronDown, null, Modifier.size(18.dp).rotate(if (fixesOpen) 180f else 0f))
            }
            if (fixesOpen) entry.fixes.forEach {
                Text("•  $it", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
    OutlinedButton(onClick = { runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(changelogUrl(german))).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } },
        modifier = Modifier.fillMaxWidth()) {
        Icon(Icons.AutoMirrored.Rounded.OpenInNew, null, Modifier.size(18.dp)); Spacer(Modifier.width(8.dp)); Text(strings.getString(R.string.settings2_changelog_all))
    }
    Text(strings.getString(R.string.update_privacy), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
}
